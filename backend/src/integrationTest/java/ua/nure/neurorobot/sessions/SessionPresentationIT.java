package ua.nure.neurorobot.sessions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import ua.nure.neurorobot.realtime.StompTestClient;
import ua.nure.neurorobot.realtime.StompTestClient.Frame;
import ua.nure.neurorobot.realtime.service.Audience;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;

/** Rows I01 to I09: the presentation command over REST, its columns, the screen snapshot, the screen topic and the limit. */
class SessionPresentationIT extends SessionItSupport {

    private static final String PROBE = "it.probe";
    private static final int AUTHENTICATED_PER_MINUTE = 120;

    /** The three presentation columns of a session row. */
    private record Columns(Integer slide, long version, UUID commandId) {
    }

    @Autowired
    private RealtimePublisher publisher;

    @Value("${neurorobot.public-base-url}")
    private String publicBaseUrl;

    private final List<StompTestClient> clients = new ArrayList<>();

    @AfterEach
    void closeClients() {
        clients.forEach(StompTestClient::close);
        clients.clear();
    }

    // ---- helpers

    private static String path(UUID sessionId) {
        return SESSIONS + "/" + sessionId + "/presentation";
    }

    private static String body(UUID commandId, long expected, Integer slide) {
        return "{\"commandId\":\"" + commandId + "\",\"expectedStateVersion\":" + expected + ",\"slideIndex\":" + slide + "}";
    }

    private HttpResponse<String> present(UUID sessionId, long expected, Integer slide) throws Exception {
        return adminPost(path(sessionId), body(UUID.randomUUID(), expected, slide));
    }

    private Columns columns(UUID sessionId) {
        return jdbc.queryForObject("SELECT presentation_slide, presentation_version, presentation_command_id FROM game_sessions WHERE id = ?",
                (rs, row) -> new Columns(rs.getObject("presentation_slide", Integer.class), rs.getLong("presentation_version"),
                        rs.getObject("presentation_command_id", UUID.class)), sessionId);
    }

    private static String screenViewPath(UUID sessionId) {
        return "/api/v1/screen/" + sessionId + "/session";
    }

    private Json screenPresentation(Created session) throws Exception {
        return ok(screenGet(screenViewPath(session.id()), session.screenToken())).get("presentation");
    }

    /** A POST to an admin route with the given cookie only (plus the CSRF cookie and header as the support class sets them). */
    private HttpResponse<String> postWithCookie(String path, String body, String cookie) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri(path)).header("Content-Type", "application/json")
                .header("Cookie", cookie + "; XSRF-TOKEN=" + csrf).header("X-XSRF-TOKEN", csrf)
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private StompTestClient connect(String role, String cookie) throws Exception {
        URI base = URI.create(publicBaseUrl.trim());
        String origin = base.getScheme() + "://" + base.getRawAuthority();
        StompTestClient client = StompTestClient.connect("ws://localhost:" + uri("/").getPort() + "/ws?role=" + role, cookie, origin);
        clients.add(client);
        return client;
    }

    /** Subscribes and waits until the subscription is live: probe messages go out until one arrives, then they are drained. */
    private BlockingQueue<Frame> subscribe(StompTestClient client, UUID sessionId, String destination, Audience audience)
            throws InterruptedException {
        BlockingQueue<Frame> frames = client.subscribe(destination);
        RealtimeMessage probe = new RealtimeMessage(sessionId, Set.of(audience), null, PROBE, Map.of("probe", true));
        boolean live = false;
        for (int attempt = 0; attempt < 50 && !live; attempt++) {
            publisher.publishAfterCommit(probe);
            live = frames.poll(200, TimeUnit.MILLISECONDS) != null;
        }
        assertThat(live).as("subscription to " + destination + " live").isTrue();
        while (frames.poll(300, TimeUnit.MILLISECONDS) != null) {
            // drain the remaining probes
        }
        return frames;
    }

    /** The next frame that is not a probe. */
    private static Frame next(BlockingQueue<Frame> frames) throws InterruptedException {
        long deadline = System.nanoTime() + WAIT * 1_000_000_000L;
        while (System.nanoTime() < deadline) {
            Frame frame = frames.poll(1, TimeUnit.SECONDS);
            if (frame != null && !PROBE.equals(frame.headers().getFirst("event-type"))) {
                return frame;
            }
        }
        throw new AssertionError("no frame within " + WAIT + " s");
    }

    /** Within half a second no frame but a probe arrives. */
    private static void assertSilent(String what, BlockingQueue<Frame> frames) throws InterruptedException {
        long deadline = System.nanoTime() + 500_000_000L;
        long left = 500_000_000L;
        while (left > 0) {
            Frame frame = frames.poll(left, TimeUnit.NANOSECONDS);
            if (frame != null) {
                assertThat(frame.headers().getFirst("event-type")).as("frame on " + what).isEqualTo(PROBE);
            }
            left = deadline - System.nanoTime();
        }
    }

    // ---- rows

    // red when: the command also increments state_version or writes a control row, the columns are not stored, or the
    // screen snapshot (screen cookie or owner) does not carry the stored presentation
    @Test
    void I01_present_ownerPostsSlide3_answersStoresAndShowsOnTheSnapshot_sessionVersionAndControlRowsUntouched() throws Exception {
        Created session = newSession();
        long versionBefore = versionInDb(session.id());
        List<String> controlBefore = controlTypes(session.id());
        UUID commandId = UUID.randomUUID();

        Json answer = ok(adminPost(path(session.id()), body(commandId, 0, 3)));

        assertThat(answer.get("slideIndex").number()).isEqualTo(3);
        assertThat(answer.get("version").number()).isEqualTo(1);
        assertThat(columns(session.id())).isEqualTo(new Columns(3, 1L, commandId));
        Json byScreen = screenPresentation(session);
        assertThat(byScreen.get("slideIndex").number()).isEqualTo(3);
        assertThat(byScreen.get("version").number()).isEqualTo(1);
        Json byOwner = ok(adminGet(screenViewPath(session.id()))).get("presentation");
        assertThat(byOwner.raw()).isEqualTo(byScreen.raw());
        assertThat(versionInDb(session.id())).isEqualTo(versionBefore);
        assertThat(controlTypes(session.id())).isEqualTo(controlBefore);
    }

    // red when: the owner check is removed (another teacher is accepted), a missing cookie is not 401, a missing CSRF
    // token is not CSRF_INVALID, an unknown id is not 404, or a refused request changes a column
    @Test
    void I02_present_noCookieNoCsrfAnotherTeacherScreenCookieUnknownSession_areRefused_nothingChanges() throws Exception {
        Created session = newSession();
        String valid = body(UUID.randomUUID(), 0, 3);
        Admin other = newAdmin();

        problem(postJson(path(session.id()), valid, csrf), 401, "UNAUTHENTICATED");
        problem(adminPostWithoutCsrf(path(session.id()), valid), 403, "CSRF_INVALID");
        problem(adminPost(other, path(session.id()), valid), 403, "FORBIDDEN");
        // the filter reads only nr_admin on /admin/**: a screen cookie alone is no principal at all (401), not a 403
        problem(postWithCookie(path(session.id()), valid, "nr_screen=" + session.screenToken()), 401, "UNAUTHENTICATED");
        problem(adminPost(path(UUID.randomUUID()), valid), 404, "SESSION_NOT_FOUND");

        assertThat(columns(session.id())).isEqualTo(new Columns(null, 0L, null));
        assertThat(versionInDb(session.id())).isZero();
    }

    // red when: @Max(99) or @Min(0) is removed from slideIndex, @NotNull from commandId or @Min(0) from expectedStateVersion,
    // or a refused command changes a column
    @Test
    void I03_present_slide100SlideMinus1MissingCommandIdNegativeExpectedVersion_are400ValidationFailed_nothingChanges() throws Exception {
        Created session = newSession();
        UUID id = UUID.randomUUID();

        Json tooHigh = problem(adminPost(path(session.id()), body(id, 0, 100)), 400, "VALIDATION_FAILED");
        Json negative = problem(adminPost(path(session.id()), body(id, 0, -1)), 400, "VALIDATION_FAILED");
        Json noCommand = problem(adminPost(path(session.id()), "{\"expectedStateVersion\":0,\"slideIndex\":1}"), 400, "VALIDATION_FAILED");
        Json badVersion = problem(adminPost(path(session.id()), body(id, -1, 1)), 400, "VALIDATION_FAILED");

        assertThat(tooHigh.get("errors").items()).extracting(error -> error.get("field").text()).contains("slideIndex");
        assertThat(negative.get("errors").items()).extracting(error -> error.get("field").text()).contains("slideIndex");
        assertThat(noCommand.get("errors").items()).extracting(error -> error.get("field").text()).contains("commandId");
        assertThat(badVersion.get("errors").items()).extracting(error -> error.get("field").text()).contains("expectedStateVersion");
        assertThat(columns(session.id())).isEqualTo(new Columns(null, 0L, null));
    }

    // red when: the controller never sets Idempotent-Replay, the replay writes again (version 2) or answers another body,
    // or the same command id with another slide is not COMMAND_ID_REUSED
    @Test
    void I04_present_sameBodyTwice_replaysWithHeader_sameIdWithAnotherSlideIsCommandIdReused() throws Exception {
        Created session = newSession();
        UUID commandId = UUID.randomUUID();
        String same = body(commandId, 0, 3);

        HttpResponse<String> first = adminPost(path(session.id()), same);
        HttpResponse<String> second = adminPost(path(session.id()), same);

        assertThat(first.statusCode()).as(first.body()).isEqualTo(200);
        assertThat(second.statusCode()).as(second.body()).isEqualTo(200);
        assertThat(first.headers().firstValue("Idempotent-Replay")).isEmpty();
        assertThat(second.headers().firstValue("Idempotent-Replay")).contains("true");
        assertThat(json(second.body()).raw()).isEqualTo(json(first.body()).raw());
        assertThat(json(second.body()).get("version").number()).isEqualTo(1);
        assertThat(columns(session.id())).isEqualTo(new Columns(3, 1L, commandId));

        problem(adminPost(path(session.id()), body(commandId, 0, 4)), 409, "COMMAND_ID_REUSED");

        assertThat(columns(session.id())).isEqualTo(new Columns(3, 1L, commandId));
    }

    // red when: the conflict reports the session's state_version instead of the presentation version, or the stale
    // command is applied, or the command is refused while the session is paused
    @Test
    void I05_present_staleExpectedVersionInAPause_is409WithThePresentationVersion_rowUnchanged() throws Exception {
        Created session = newSession();
        run(session.id(), "start", 0);
        pause(session.id(), 1, "Eyes on me");
        assertThat(versionInDb(session.id())).isEqualTo(2L);
        UUID accepted = UUID.randomUUID();
        ok(adminPost(path(session.id()), body(accepted, 0, 1)));

        Json conflict = problem(present(session.id(), 0, 2), 409, "STATE_VERSION_CONFLICT");

        assertThat(conflict.get("currentStateVersion").number()).isEqualTo(1);
        assertThat(columns(session.id())).isEqualTo(new Columns(1, 1L, accepted));
        assertThat(versionInDb(session.id())).isEqualTo(2L);
    }

    // red when: the message goes to Audience.SESSION instead of SCREEN, is sent before the commit, carries another type,
    // session version or data, or a refused command sends a frame
    @Test
    void I06_present_screenTopicGetsPresentationUpdated_sessionTopicSilent_refusedCommandSendsNothing() throws Exception {
        Created session = newSession();
        StompTestClient screen = connect("screen", "nr_screen=" + session.screenToken());
        BlockingQueue<Frame> screenFrames = subscribe(screen, session.id(), "/topic/screen." + session.id(), Audience.SCREEN);
        StompTestClient teacher = connect("admin", "nr_admin=" + admin.token());
        BlockingQueue<Frame> sessionFrames = subscribe(teacher, session.id(), "/topic/session." + session.id(), Audience.SESSION);

        HttpResponse<String> answer = adminPost(path(session.id()), body(UUID.randomUUID(), 0, 3));

        Json accepted = ok(answer);
        Frame frame = next(screenFrames);
        Json envelope = json(frame.body());
        assertThat(frame.headers().getFirst("event-type")).isEqualTo("presentation.updated");
        assertThat(envelope.get("type").text()).isEqualTo("presentation.updated");
        assertThat(envelope.get("sessionVersion").number()).isEqualTo(versionInDb(session.id())).isZero();
        assertThat(envelope.get("data").raw()).isEqualTo(accepted.raw());
        assertSilent("the session topic", sessionFrames);

        problem(present(session.id(), 0, 4), 409, "STATE_VERSION_CONFLICT");

        assertSilent("the screen topic after a refusal", screenFrames);
        assertSilent("the session topic after a refusal", sessionFrames);
    }

    // red when: presentation() ignores the status (a finished or cancelled session still shows the slide), or the
    // command is accepted on a finished or cancelled session
    @Test
    void I07_present_finishedAndCancelledSessions_showNoSlide_commandIsSessionFinished() throws Exception {
        Created finished = newSession();
        run(finished.id(), "start", 0);
        ok(adminPost(path(finished.id()), body(UUID.randomUUID(), 0, 4)));
        assertThat(screenPresentation(finished).get("slideIndex").number()).isEqualTo(4);
        run(finished.id(), "finish", 1);

        Json afterFinish = screenPresentation(finished);
        problem(present(finished.id(), 1, 5), 409, "SESSION_FINISHED");

        assertThat(afterFinish.get("slideIndex").isNull()).isTrue();
        assertThat(afterFinish.get("version").number()).isEqualTo(1);

        Created cancelled = newSession();
        ok(adminPost(path(cancelled.id()), body(UUID.randomUUID(), 0, 2)));
        ok(command(admin, cancelled.id(), "cancel", 0));

        Json afterCancel = screenPresentation(cancelled);
        problem(present(cancelled.id(), 1, 5), 409, "SESSION_FINISHED");

        assertThat(afterCancel.get("slideIndex").isNull()).isTrue();
        assertThat(afterCancel.get("version").number()).isEqualTo(1);
    }

    // red when: the migration drops ck_session_presentation_slide or ck_session_presentation_version, gives the columns
    // other defaults, or is not applied as Flyway version 2
    @Test
    void I08_migration_freshSessionHasNoPresentation_constraintsRejectBadValues_flywayHoldsVersion2() throws Exception {
        Created session = newSession();
        UUID id = session.id();

        assertThat(columns(id)).isEqualTo(new Columns(null, 0L, null));
        assertThatThrownBy(() -> jdbc.update("UPDATE game_sessions SET presentation_slide = 100 WHERE id = ?", id))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE game_sessions SET presentation_slide = -1 WHERE id = ?", id))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE game_sessions SET presentation_version = -1 WHERE id = ?", id))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(columns(id)).isEqualTo(new Columns(null, 0L, null));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM flyway_schema_history WHERE version = ? AND success", Long.class, "2"))
                .isEqualTo(1L);
    }

    // red when: the principal bucket is skipped in RateLimitInterceptor (no 429), or the 429 lacks the code or Retry-After
    @Test
    void I09_present_beyondTheAuthenticatedLimitWithinAMinute_is429RateLimitedWithRetryAfter() throws Exception {
        Admin fresh = newAdmin();
        long start = System.nanoTime();
        Created session = newSession(fresh);
        String same = body(UUID.randomUUID(), 0, 3);
        int sent = 1;

        for (int n = sent + 1; n <= 3 * AUTHENTICATED_PER_MINUTE; n++) {
            HttpResponse<String> answer = adminPost(fresh, path(session.id()), same);
            if (answer.statusCode() == 429) {
                double elapsedSeconds = (System.nanoTime() - start) / 1e9;
                long latest = AUTHENTICATED_PER_MINUTE + 1 + (long) Math.floor(elapsedSeconds * AUTHENTICATED_PER_MINUTE / 60.0);
                assertThat((long) n).as("request of the first 429, after %.1f s".formatted(elapsedSeconds))
                        .isBetween((long) AUTHENTICATED_PER_MINUTE + 1, latest);
                assertThat(json(answer.body()).get("code").text()).isEqualTo("RATE_LIMITED");
                assertThat(Integer.parseInt(answer.headers().firstValue("Retry-After").orElseThrow())).isGreaterThanOrEqualTo(1);
                return;
            }
            assertThat(answer.statusCode()).as("request " + n + ": " + answer.body()).isEqualTo(200);
        }
        throw new AssertionError("no 429 within " + 3 * AUTHENTICATED_PER_MINUTE + " requests");
    }

    // red when: the read answers a constant, drops the slide or the version, or is not mapped
    @Test
    void I11_getPresentation_owner_answers200WithSlideAndVersion() throws Exception {
        Created session = newSession();
        ok(adminPost(path(session.id()), body(UUID.randomUUID(), 0, 3)));

        Json answer = ok(adminGet(path(session.id())));

        assertThat(answer.get("slideIndex").number()).isEqualTo(3);
        assertThat(answer.get("version").number()).isEqualTo(1);
    }

    // red when: the owner check is removed from ownedPresentation
    @Test
    void I12_getPresentation_anotherTeacher_is403Forbidden() throws Exception {
        Created session = newSession();

        problem(adminGet(newAdmin(), path(session.id())), 403, "FORBIDDEN");
    }

    // red when: the admin routes also read the screen cookie (rolesFor returns the screen role first), so that a screen
    // cookie alone becomes a principal and the answer is 403 instead of 401, or the route is open without a cookie
    @Test
    void I13_getPresentation_noCookieAndScreenCookieAlone_are401Unauthenticated() throws Exception {
        Created session = newSession();

        problem(get(path(session.id())), 401, "UNAUTHENTICATED");
        HttpResponse<String> byScreenCookie = http.send(HttpRequest.newBuilder(uri(path(session.id())))
                .header("Cookie", "nr_screen=" + session.screenToken()).GET().build(), HttpResponse.BodyHandlers.ofString());
        problem(byScreenCookie, 401, "UNAUTHENTICATED");
    }

    // red when: the screen cookie of another session blocks the admin cookie (the route reads the wrong role first or
    // refuses the pair): the lecturer's remote then cannot read its own presentation
    @Test
    void I14_getPresentation_adminCookieWithTheScreenCookieOfAnotherSession_is200() throws Exception {
        Created session = newSession();
        ok(adminPost(path(session.id()), body(UUID.randomUUID(), 0, 5)));
        Created earlier = newSession(newAdmin());
        HttpRequest request = HttpRequest.newBuilder(uri(path(session.id())))
                .header("Cookie", "nr_admin=" + admin.token() + "; nr_screen=" + earlier.screenToken()).GET().build();

        Json answer = ok(http.send(request, HttpResponse.BodyHandlers.ofString()));

        assertThat(answer.get("slideIndex").number()).isEqualTo(5);
        assertThat(answer.get("version").number()).isEqualTo(1);
    }

    // red when: the owner check runs before the lookup, or an unknown session answers 200
    @Test
    void I15_getPresentation_unknownSession_is404SessionNotFound() throws Exception {
        problem(adminGet(path(UUID.randomUUID())), 404, "SESSION_NOT_FOUND");
    }

    // red when: the read ignores the status (a finished or cancelled session still shows its slide)
    @Test
    void I16_getPresentation_finishedAndCancelledSessions_nullSlideStoredVersion() throws Exception {
        Created finished = newSession();
        run(finished.id(), "start", 0);
        ok(adminPost(path(finished.id()), body(UUID.randomUUID(), 0, 4)));
        run(finished.id(), "finish", 1);

        Json afterFinish = ok(adminGet(path(finished.id())));

        assertThat(afterFinish.get("slideIndex").isNull()).isTrue();
        assertThat(afterFinish.get("version").number()).isEqualTo(1);

        Created cancelled = newSession();
        ok(adminPost(path(cancelled.id()), body(UUID.randomUUID(), 0, 2)));
        ok(command(admin, cancelled.id(), "cancel", 0));

        Json afterCancel = ok(adminGet(path(cancelled.id())));

        assertThat(afterCancel.get("slideIndex").isNull()).isTrue();
        assertThat(afterCancel.get("version").number()).isEqualTo(1);
    }
}
