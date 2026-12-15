package ua.nure.neurorobot.scores;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.ai.ModelValidator;
import ua.nure.neurorobot.participants.service.ParticipantStateService;
import ua.nure.neurorobot.realtime.StompTestClient;
import ua.nure.neurorobot.realtime.StompTestClient.Frame;
import ua.nure.neurorobot.realtime.service.Audience;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;
import ua.nure.neurorobot.scores.service.BestScoreUpdate;
import ua.nure.neurorobot.scores.service.ScoreService;
import ua.nure.neurorobot.scores.service.SettledAttempt;
import ua.nure.neurorobot.sessions.SessionItSupport;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.simulation.ReferenceModels;

/**
 * Base of the integration tests of feature 12. Everything is real (no mocks): a teacher with a cookie, a robotics session,
 * pupils that join over REST from client addresses of their own, and settles that go through the same two calls as the
 * tick of feature 10 (the session row {@code FOR SHARE}, then {@code ParticipantStateService.mutate}, and inside it
 * {@code ScoreService.updateBest}). Frames are read from real STOMP sockets with {@code BlockingQueue.poll}; database
 * facts are polled with a deadline; nothing sleeps.
 *
 * <p>Deviation from the plan's helper: {@link #insertAttempt} writes an ABORTED row, not a RUNNING one. A pupil may have
 * only one RUNNING attempt (index {@code uq_one_active_attempt_per_player}), and the tests settle up to three attempts
 * of one pupil. Scores need the row only for the foreign key {@code fk_best_attempt_same_owner_stage}.
 */
public abstract class ScoresItSupport extends SessionItSupport {

    protected static final String PLAYER = "/api/v1/player";

    /** Parser of bodies and frames. */
    protected static final JsonMapper TREES = JsonMapper.builder().build();

    private static final AtomicInteger ADDRESSES = new AtomicInteger();
    private static final Pattern PLAYER_COOKIE = Pattern.compile("nr_player=([^;]+)");
    private static final String PROBE = "it.probe";
    private static final String UPDATED = "leaderboard.updated";

    @Autowired
    protected SessionQuery sessionQuery;

    @Autowired
    protected ParticipantStateService stateService;

    @Autowired
    protected ScoreService scoreService;

    @Autowired
    protected PlatformTransactionManager transactionManager;

    @Autowired
    protected ModelValidator validator;

    @Autowired
    protected RealtimePublisher publisher;

    @Value("${neurorobot.public-base-url}")
    private String publicBaseUrl;

    private final List<Feed> feeds = new ArrayList<>();

    /** A joined pupil: ids and the raw value of the cookie {@code nr_player}. */
    protected record Pupil(UUID id, UUID sessionId, String token) {
    }

    /** A settled attempt of a test: its row and what {@code updateBest} answered. */
    protected record Played(UUID attemptId, BestScoreUpdate update) {
    }

    /** The frames of one subscription. */
    public static final class Feed implements AutoCloseable {

        private final StompTestClient client;
        private final BlockingQueue<Frame> frames;

        Feed(StompTestClient client, BlockingQueue<Frame> frames) {
            this.client = client;
            this.frames = frames;
        }

        /** The next envelope of the given event type within the time, or null; other frames are skipped. */
        public JsonNode next(String type, long timeoutMillis) throws InterruptedException {
            long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
            while (true) {
                long left = deadline - System.nanoTime();
                if (left <= 0) {
                    return null;
                }
                Frame frame = frames.poll(left, TimeUnit.NANOSECONDS);
                if (frame == null) {
                    return null;
                }
                if (type.equals(frame.headers().getFirst("event-type"))) {
                    return TREES.readTree(frame.body());
                }
            }
        }

        /** The next {@code leaderboard.updated} envelope within the time, or null. */
        public JsonNode next(long timeoutMillis) throws InterruptedException {
            return next(UPDATED, timeoutMillis);
        }

        /** Every {@code leaderboard.updated} envelope until nothing came for the quiet time. */
        public List<JsonNode> collect(long quietMillis) throws InterruptedException {
            List<JsonNode> all = new ArrayList<>();
            JsonNode envelope = next(quietMillis);
            while (envelope != null) {
                all.add(envelope);
                envelope = next(quietMillis);
            }
            return all;
        }

        @Override
        public void close() {
            client.close();
        }
    }

    @AfterEach
    void closeFeeds() {
        feeds.forEach(Feed::close);
        feeds.clear();
    }

    // ---- pupils

    private static String nextAddress() {
        int n = ADDRESSES.incrementAndGet();
        return "10.12." + (n / 250) + "." + (n % 250 + 1);
    }

    /** Joins the session from a client address of its own and asserts 201. */
    protected Pupil join(Created session, String alias) throws Exception {
        String body = "{\"commandId\":\"" + UUID.randomUUID() + "\",\"sessionCode\":\"" + session.code() + "\",\"alias\":\"" + alias
                + "\",\"robotName\":\"Bolt\",\"avatar\":{\"bodyColor\":\"SKY\",\"eyeStyle\":\"ROUND\",\"detail\":\"NONE\"}}";
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(uri("/api/v1/join"))
                .header("Content-Type", "application/json").header("X-Forwarded-For", nextAddress())
                .header("Cookie", "XSRF-TOKEN=" + csrf).header("X-XSRF-TOKEN", csrf)
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        JsonNode joined = TREES.readTree(response.body());
        String token = null;
        for (String header : response.headers().allValues("Set-Cookie")) {
            Matcher matcher = PLAYER_COOKIE.matcher(header);
            if (matcher.find()) {
                token = matcher.group(1);
            }
        }
        assertThat(token).as("nr_player cookie").isNotNull();
        return new Pupil(UUID.fromString(joined.path("participantId").asString()),
                UUID.fromString(joined.path("sessionId").asString()), token);
    }

    protected HttpResponse<String> playerGet(Pupil pupil, String path) throws Exception {
        return http.send(HttpRequest.newBuilder(uri(path)).header("Cookie", "nr_player=" + pupil.token()).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    // ---- session commands (current version from the database)

    protected void start(Created session) throws Exception {
        run(session.id(), "start", versionInDb(session.id()));
    }

    protected void finish(Created session) throws Exception {
        run(session.id(), "finish", versionInDb(session.id()));
    }

    protected static String leaderboardPath(UUID sessionId) {
        return "/api/v1/screen/" + sessionId + "/leaderboard";
    }

    protected HttpResponse<String> leaderboardAsScreen(Created session) throws Exception {
        return screenGet(leaderboardPath(session.id()), session.screenToken());
    }

    // ---- settles

    /** A row for the attempt of a pupil (state ABORTED, no scores): the foreign key of the best row needs it. */
    protected UUID insertAttempt(Pupil pupil, int stage, int attemptNo) {
        UUID id = UUID.randomUUID();
        UUID model = jdbc.queryForObject("SELECT current_model_id FROM participant_state WHERE participant_id = ?", UUID.class,
                pupil.id());
        jdbc.update("INSERT INTO attempts (id, participant_id, stage_no, attempt_no, model_id, world_key, world_version, "
                        + "environment_seed, environment_digest, command_id, status, end_reason, started_at, finished_at, current_state) "
                        + "VALUES (?, ?, ?, ?, ?, 'robotics', '1.0.0', 1, ?, ?, 'ABORTED', 'STAGE_CLOSED', now(), now(), '{}'::jsonb)",
                id, pupil.id(), stage, attemptNo, model, "0".repeat(64), UUID.randomUUID());
        return id;
    }

    /** A successful attempt with its row, not settled yet. */
    protected SettledAttempt winning(Pupil pupil, int stage, int attemptNo, String quality, String speed, String combined, int ticks) {
        UUID attemptId = insertAttempt(pupil, stage, attemptNo);
        return new SettledAttempt(pupil.sessionId(), pupil.id(), attemptId, stage, attemptNo, true, new BigDecimal(quality),
                new BigDecimal(speed), new BigDecimal(combined), ticks, Instant.now());
    }

    /** A failed attempt with its row, not settled yet. */
    protected SettledAttempt losing(Pupil pupil, int stage, int attemptNo) {
        UUID attemptId = insertAttempt(pupil, stage, attemptNo);
        return new SettledAttempt(pupil.sessionId(), pupil.id(), attemptId, stage, attemptNo, false, null, null,
                new BigDecimal("0.000"), 40, Instant.now());
    }

    /** The settle of feature 10's tick: session row FOR SHARE, then {@code mutate}, and {@code updateBest} inside it. */
    protected BestScoreUpdate settle(SettledAttempt attempt) {
        return new TransactionTemplate(transactionManager).execute(status -> {
            sessionQuery.lockForPlayerCommand(attempt.sessionId());
            return stateService.mutate(attempt.participantId(), context -> scoreService.updateBest(attempt));
        });
    }

    /** A settle whose transaction fails after {@code updateBest}. */
    protected void settleAndFail(SettledAttempt attempt) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            sessionQuery.lockForPlayerCommand(attempt.sessionId());
            stateService.mutate(attempt.participantId(), context -> scoreService.updateBest(attempt));
            throw new IllegalStateException("the settle fails after updateBest");
        });
    }

    protected Played win(Pupil pupil, int stage, int attemptNo, String quality, String speed, String combined, int ticks) {
        SettledAttempt attempt = winning(pupil, stage, attemptNo, quality, speed, combined, ticks);
        return new Played(attempt.attemptId(), settle(attempt));
    }

    protected Played lose(Pupil pupil, int stage, int attemptNo) {
        SettledAttempt attempt = losing(pupil, stage, attemptNo);
        return new Played(attempt.attemptId(), settle(attempt));
    }

    // ---- database

    protected long leaderboardVersionInDb(UUID sessionId) {
        return jdbc.queryForObject("SELECT leaderboard_version FROM game_sessions WHERE id = ?", Long.class, sessionId);
    }

    protected List<Map<String, Object>> bestRows(UUID participantId) {
        return jdbc.queryForList("SELECT stage_no, attempt_id, attempt_no, quality_score, speed_score, combined_score, simulated_ticks "
                + "FROM best_stage_scores WHERE participant_id = ? ORDER BY stage_no", participantId);
    }

    /** The stored final table, or null. */
    protected JsonNode storedFinal(UUID sessionId) {
        List<String> stored = jdbc.queryForList("SELECT CAST(final_leaderboard AS text) FROM game_sessions WHERE id = ? "
                + "AND final_leaderboard IS NOT NULL", String.class, sessionId);
        return stored.isEmpty() ? null : TREES.readTree(stored.get(0));
    }

    protected int finalJournalRows(UUID sessionId) {
        return jdbc.queryForObject("SELECT count(*) FROM game_events WHERE session_id = ? AND event_type = 'leaderboard_changed' "
                + "AND actor = 'SYSTEM' AND payload ->> 'finalTable' = 'true'", Integer.class, sessionId);
    }

    protected int liveJournalRows(UUID sessionId) {
        return jdbc.queryForObject("SELECT count(*) FROM game_events WHERE session_id = ? AND event_type = 'leaderboard_changed' "
                + "AND payload ->> 'finalTable' = 'false'", Integer.class, sessionId);
    }

    // ---- sockets

    private String origin() {
        URI base = URI.create(publicBaseUrl.trim());
        return base.getScheme() + "://" + base.getRawAuthority();
    }

    private Feed feed(String role, String cookie, String destination, RealtimeMessage probe) throws Exception {
        StompTestClient client = StompTestClient.connect("ws://localhost:" + uri("/").getPort() + "/ws?role=" + role, cookie, origin());
        BlockingQueue<Frame> frames = client.subscribe(destination);
        boolean live = false;
        for (int attempt = 0; attempt < 50 && !live; attempt++) {
            publisher.publishAfterCommit(probe);
            live = frames.poll(200, TimeUnit.MILLISECONDS) != null;
        }
        assertThat(live).as("subscription to " + destination + " live").isTrue();
        while (frames.poll(300, TimeUnit.MILLISECONDS) != null) {
            // drain the remaining probes
        }
        Feed feed = new Feed(client, frames);
        feeds.add(feed);
        return feed;
    }

    /** The projector of the session on {@code /topic/screen.{id}}, subscribed and live. */
    protected Feed screenFeed(Created session) throws Exception {
        return feed("screen", "nr_screen=" + session.screenToken(), "/topic/screen." + session.id(),
                new RealtimeMessage(session.id(), Set.of(Audience.SCREEN), null, PROBE, Map.of("probe", true)));
    }

    /** The teacher's board of the session on {@code /topic/admin.{id}}, subscribed and live. */
    protected Feed adminFeed(Created session) throws Exception {
        return feed("admin", "nr_admin=" + admin.token(), "/topic/admin." + session.id(),
                new RealtimeMessage(session.id(), Set.of(Audience.ADMIN), null, PROBE, Map.of("probe", true)));
    }

    /** The pupil's own queue, subscribed and live. */
    protected Feed playerFeed(Pupil pupil) throws Exception {
        return feed("player", "nr_player=" + pupil.token(), "/user/queue/player",
                new RealtimeMessage(pupil.sessionId(), Set.of(Audience.PLAYER), pupil.id(), PROBE, Map.of("probe", true)));
    }

    /** Waits until no live table has come for 900 ms: every flush of the setup is out, nothing is pending. */
    protected void quiet(Feed feed) throws Exception {
        feed.collect(900);
    }

    // ---- the reference model and a real run (copy of the fixture of feature 10)

    /** Installs the reference weights as the pupil's current model: revision 2, origin ARCHITECTURE. */
    protected void installReferenceModel(Pupil pupil) {
        ReferenceModels.Built model = ReferenceModels.ref();
        UUID initial = jdbc.queryForObject("SELECT current_model_id FROM participant_state WHERE participant_id = ?", UUID.class,
                pupil.id());
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO model_versions (id, participant_id, parent_model_id, revision, stage_no, origin, architecture, "
                        + "parameters, parameters_sha256) VALUES (?, ?, ?, 2, 1, 'ARCHITECTURE', ?::jsonb, ?::jsonb, ?)",
                id, pupil.id(), initial, TREES.writeValueAsString(model.architecture()),
                TREES.writeValueAsString(model.parameters()), validator.computeHash(model.parameters()));
        jdbc.update("UPDATE participant_state SET current_model_id = ? WHERE participant_id = ?", id, pupil.id());
    }

    protected long participantVersion(UUID participantId) {
        return jdbc.queryForObject("SELECT state_version FROM participant_state WHERE participant_id = ?", Long.class, participantId);
    }

    /** Starts a scored attempt over REST with a fresh command id and the current participant version; returns the attempt id. */
    protected UUID startAttempt(Pupil pupil) throws Exception {
        String body = "{\"commandId\":\"" + UUID.randomUUID() + "\",\"expectedStateVersion\":" + participantVersion(pupil.id()) + "}";
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(uri(PLAYER + "/attempts"))
                .header("Content-Type", "application/json")
                .header("Cookie", "nr_player=" + pupil.token() + "; XSRF-TOKEN=" + csrf).header("X-XSRF-TOKEN", csrf)
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return UUID.fromString(TREES.readTree(response.body()).path("attempt").path("id").asString());
    }

    protected String attemptStatus(UUID attemptId) {
        List<String> rows = jdbc.queryForList("SELECT status FROM attempts WHERE id = ?", String.class, attemptId);
        return rows.isEmpty() ? null : rows.get(0);
    }
}
