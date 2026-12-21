package ua.nure.neurorobot.participants;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.auth.service.ParticipantAuthService;
import ua.nure.neurorobot.models.service.ModelQuery;
import ua.nure.neurorobot.participants.service.ParticipantStateService;
import ua.nure.neurorobot.realtime.service.PresencePublisher;
import ua.nure.neurorobot.scores.service.QuietLeaderboardConfig;
import ua.nure.neurorobot.scores.service.ScoreQuery;
import ua.nure.neurorobot.sessions.dto.SessionSnapshot;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.service.GuardResult;
import ua.nure.neurorobot.sessions.service.DefaultSessionQuery;
import ua.nure.neurorobot.sessions.service.DefaultSessionStateMachine;
import ua.nure.neurorobot.sessions.service.SessionState;
import ua.nure.neurorobot.sessions.service.SessionWorld;
import ua.nure.neurorobot.support.AbstractIT;
import ua.nure.neurorobot.support.SessionFixture;
import ua.nure.neurorobot.worlds.service.WorldConfigService;

/**
 * Base of the participants integration tests: the real participants, auth, wallet and sync beans on real PostgreSQL,
 * with the ports of the sessions, worlds, models and scores modules mocked (they are still stubs or belong to other
 * features). The session of a test is a {@link SessionFixture} whose answers the mocks give through
 * {@link #stubSession}; the world is the installed {@code robotics 1.0.0}, so that the start-budget listener of the
 * wallet can read its economy. Every request carries its own {@code X-Forwarded-For} address, so that the rate
 * limits of one test never touch another.
 */
@Import({ParticipantsItConfig.class, QuietLeaderboardConfig.class})
public abstract class AbstractParticipantsIT extends AbstractIT {

    /** Parser of response bodies. */
    protected static final JsonMapper JSON = JsonMapper.builder().build();

    /** The avatar of the test joins. */
    protected static final String AVATAR_JSON = "{\"bodyColor\":\"SKY\",\"eyeStyle\":\"ROUND\",\"detail\":\"NONE\"}";

    private static final AtomicInteger ADDRESSES = new AtomicInteger();
    private static final Pattern PLAYER_COOKIE = Pattern.compile("nr_player=([^;]+)");

    /** 06's bean; it implements SessionQuery and SessionVersionSource, so this one mock serves both ports. */
    @MockitoBean
    protected DefaultSessionQuery sessionQuery;

    @MockitoBean
    protected DefaultSessionStateMachine stateMachine;

    @MockitoBean
    protected WorldConfigService worldConfig;

    @MockitoBean
    protected ModelQuery modelQuery;

    @MockitoBean
    protected ScoreQuery scoreQuery;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected PlatformTransactionManager transactionManager;

    @Autowired
    protected ApplicationEventPublisher eventPublisher;

    @Autowired
    protected ParticipantStateService stateService;

    @Autowired
    protected ParticipantAuthService authService;

    @Autowired
    protected PresencePublisher presencePublisher;

    /** The client address of this test (the key of its rate limits). */
    protected final String address = nextAddress();

    private final List<SessionFixture> fixtures = new ArrayList<>();
    private String csrfToken;

    /** A joined participant: the ids, the recovery code and the player token of its cookie. */
    protected record Joined(UUID participantId, UUID sessionId, String recoveryCode, String token) {
    }

    @BeforeEach
    void wireSessionPorts() {
        when(sessionQuery.currentVersion(any())).thenReturn(1L);
        when(worldConfig.getStageDefinition(anyString(), anyString(), anyInt())).thenReturn(ParticipantsItData.level(3));
        when(worldConfig.worldSummary(anyString(), anyString())).thenReturn(ParticipantsItData.worldSummary());
        when(worldConfig.worldView(anyString(), anyString())).thenReturn(ParticipantsItData.worldView());
        when(stateMachine.canJoin(any(), anyInt(), anyInt())).thenReturn(GuardResult.allow());
        when(stateMachine.canBuy(any(), any())).thenReturn(GuardResult.allow());
        when(stateMachine.canEditArchitecture(any(), any())).thenReturn(GuardResult.allow());
        when(stateMachine.canEditWeights(any(), any())).thenReturn(GuardResult.allow());
        when(stateMachine.canStartAttempt(any(), any())).thenReturn(GuardResult.allow());
        when(stateMachine.canTrain(any(), any())).thenReturn(GuardResult.allow());
        when(modelQuery.current(any())).thenAnswer(invocation -> ParticipantsItData.model());
        when(scoreQuery.playerScores(any())).thenReturn(ParticipantsItData.scores());
    }

    @AfterEach
    void deleteFixtures() {
        for (SessionFixture fixture : fixtures) {
            fixture.delete(jdbc);
        }
        fixtures.clear();
    }

    private static String nextAddress() {
        int n = ADDRESSES.incrementAndGet();
        return "10.7." + (n / 250) + "." + (n % 250 + 1);
    }

    /** A fresh session in the LOBBY, joinable for one hour, with the mocks answering for it. */
    protected SessionFixture newSession() {
        SessionFixture fixture = SessionFixture.create(jdbc, Instant.now().plus(1, ChronoUnit.HOURS));
        fixtures.add(fixture);
        stubSession(fixture, SessionStatus.LOBBY, 0, false, 1L);
        return fixture;
    }

    /** Makes the mocked session port answer consistently for the session of the fixture. */
    protected void stubSession(SessionFixture fixture, SessionStatus status, int stage, boolean paused, long version) {
        Instant now = Instant.now();
        SessionSnapshot snapshot = new SessionSnapshot(fixture.sessionId(), fixture.sessionCode(), status, stage, paused, null,
                version, ParticipantsItData.WORLD_KEY, ParticipantsItData.WORLD_VERSION, null, null,
                now.plus(1, ChronoUnit.HOURS), 0L, 0L, now);
        SessionState state = new SessionState(status, stage, paused, version);
        when(sessionQuery.findByCode(fixture.sessionCode())).thenReturn(Optional.of(snapshot));
        when(sessionQuery.snapshot(fixture.sessionId())).thenReturn(snapshot);
        when(sessionQuery.state(fixture.sessionId())).thenReturn(state);
        when(sessionQuery.lockForPlayerCommand(fixture.sessionId())).thenReturn(state);
        when(sessionQuery.world(fixture.sessionId())).thenReturn(
                new SessionWorld(ParticipantsItData.WORLD_KEY, ParticipantsItData.WORLD_VERSION, 42L));
    }

    /** The CSRF token of this test (the cookie and the header carry the same value). */
    protected String csrf() throws IOException, InterruptedException {
        if (csrfToken == null) {
            csrfToken = fetchCsrfToken();
        }
        return csrfToken;
    }

    /**
     * Sends a request from the address of this test.
     *
     * @param method      HTTP method
     * @param path        path starting with {@code /}
     * @param json        body, or null
     * @param playerToken value of the cookie {@code nr_player}, or null
     * @param withCsrf    whether the double-submit CSRF token is sent
     * @return the answer
     */
    protected HttpResponse<String> send(String method, String path, String json, String playerToken, boolean withCsrf)
            throws IOException, InterruptedException {
        return sendFrom(address, method, path, json, playerToken, withCsrf);
    }

    /** Like {@link #send} but from a given client address. */
    protected HttpResponse<String> sendFrom(String clientAddress, String method, String path, String json, String playerToken,
            boolean withCsrf) throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path)).header("X-Forwarded-For", clientAddress);
        StringBuilder cookie = new StringBuilder();
        if (playerToken != null) {
            cookie.append("nr_player=").append(playerToken);
        }
        if (withCsrf) {
            String token = csrf();
            if (cookie.length() > 0) {
                cookie.append("; ");
            }
            cookie.append("XSRF-TOKEN=").append(token);
            request.header("X-XSRF-TOKEN", token);
        }
        if (cookie.length() > 0) {
            request.header("Cookie", cookie.toString());
        }
        if ("GET".equals(method)) {
            request.GET();
        } else {
            request.header("Content-Type", "application/json");
            request.method(method, HttpRequest.BodyPublishers.ofString(json == null ? "" : json));
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    /** POST with CSRF and the player cookie. */
    protected HttpResponse<String> post(String path, String json, String playerToken) throws IOException, InterruptedException {
        return send("POST", path, json, playerToken, true);
    }

    /** The JSON body of a join request. */
    protected static String joinBody(UUID commandId, String sessionCode, String alias, String robotName) {
        return "{\"commandId\":\"" + commandId + "\",\"sessionCode\":\"" + sessionCode + "\",\"alias\":\"" + alias
                + "\",\"robotName\":\"" + robotName + "\",\"avatar\":" + AVATAR_JSON + "}";
    }

    /** Joins with a new command id and asserts 201. */
    protected Joined join(SessionFixture fixture, String alias) throws IOException, InterruptedException {
        HttpResponse<String> response = post("/api/v1/join", joinBody(UUID.randomUUID(), fixture.sessionCode(), alias, "Bolt"), null);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return joined(response);
    }

    /** Reads the ids, the recovery code and the cookie of a join answer. */
    protected static Joined joined(HttpResponse<String> response) {
        Map<String, Object> body = map(response.body());
        return new Joined(UUID.fromString((String) body.get("participantId")), UUID.fromString((String) body.get("sessionId")),
                (String) body.get("recoveryCode"), playerToken(response));
    }

    /** The value of {@code nr_player} in the {@code Set-Cookie} headers of an answer. */
    protected static String playerToken(HttpResponse<String> response) {
        for (String header : response.headers().allValues("Set-Cookie")) {
            Matcher matcher = PLAYER_COOKIE.matcher(header);
            if (matcher.find()) {
                return matcher.group(1);
            }
        }
        throw new IllegalStateException("no nr_player cookie in " + response.headers().allValues("Set-Cookie"));
    }

    /** Parses a JSON object body. */
    @SuppressWarnings("unchecked")
    protected static Map<String, Object> map(String body) {
        return (Map<String, Object>) JSON.readValue(body, Map.class);
    }

    /** The {@code code} of a problem body. */
    protected static String problemCode(HttpResponse<String> response) {
        return (String) map(response.body()).get("code");
    }

    /** A heartbeat of the participant. */
    protected HttpResponse<String> heartbeat(String token) throws IOException, InterruptedException {
        return post("/api/v1/player/heartbeat", null, token);
    }

    /** The body of a {@code SET_READY} command. */
    protected static String readyBody(UUID commandId, long expectedStateVersion, boolean ready) {
        return "{\"commandId\":\"" + commandId + "\",\"expectedStateVersion\":" + expectedStateVersion + ",\"ready\":" + ready + "}";
    }

    /** The body of a {@code COMPLETE_STAGE} command. */
    protected static String completeBody(UUID commandId, long expectedStateVersion, int stage) {
        return "{\"commandId\":\"" + commandId + "\",\"expectedStateVersion\":" + expectedStateVersion + ",\"stage\":" + stage + "}";
    }

    /** The state version of a participant. */
    protected long stateVersion(UUID participantId) {
        Long version = jdbc.queryForObject("SELECT state_version FROM participant_state WHERE participant_id = ?", Long.class,
                participantId);
        return version;
    }

    /** The status of a participant. */
    protected String status(UUID participantId) {
        return jdbc.queryForObject("SELECT status FROM participants WHERE id = ?", String.class, participantId);
    }

    /** Number of participants of a session. */
    protected int participantCount(UUID sessionId) {
        Integer count = jdbc.queryForObject("SELECT count(*) FROM participants WHERE session_id = ?", Integer.class, sessionId);
        return count;
    }

    /** Number of journal rows of a type for a participant. */
    protected int journalRows(UUID participantId, String eventType) {
        Integer count = jdbc.queryForObject("SELECT count(*) FROM game_events WHERE participant_id = ? AND event_type = ?",
                Integer.class, participantId, eventType);
        return count;
    }
}
