package ua.nure.neurorobot.attempts;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.ai.DenseNetwork;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.ai.ModelValidator;
import ua.nure.neurorobot.attempts.service.AttemptTicker;
import ua.nure.neurorobot.models.service.ModelQuery;
import ua.nure.neurorobot.realtime.StompTestClient;
import ua.nure.neurorobot.realtime.StompTestClient.Frame;
import ua.nure.neurorobot.realtime.service.Audience;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;
import ua.nure.neurorobot.simulation.GreedySimulationRunner;
import ua.nure.neurorobot.simulation.ReferenceModels;
import ua.nure.neurorobot.simulation.SimulationState;
import ua.nure.neurorobot.simulation.SimulationStep;
import ua.nure.neurorobot.support.AbstractIT;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

/**
 * Base of the integration tests of feature 10. Everything is real: a teacher with a cookie (an {@code admin_accounts}
 * row and an {@code admin_auth_sessions} row, no login), a robotics session, pupils that join over REST (each from its
 * own client address), a model installed by JDBC with the reference weights of robotics-world section 10, and the ticker
 * at its real pace. Runs are followed by polling the database, never by REST (rate limits). Every wait is bounded; rows
 * are deleted after each test (sessions first, then the admins).
 */
public abstract class AttemptItSupport extends AbstractIT {

    /** Upper bound of every wait for something that must happen, in seconds. */
    protected static final long WAIT = 20;

    /** The JSON mapper of the tests (the shape of records is the same as the application's). */
    protected static final JsonMapper JSON = JsonMapper.builder().build();

    protected static final String SESSIONS = "/api/v1/admin/sessions";
    protected static final String PLAYER = "/api/v1/player";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final AtomicInteger ADDRESSES = new AtomicInteger();
    private static final Pattern PLAYER_COOKIE = Pattern.compile("nr_player=([^;]+)");
    private static final String PROBE = "it.probe";

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected ModelValidator validator;

    @Autowired
    protected AttemptTicker ticker;

    @Autowired
    protected ModelQuery modelQuery;

    @Autowired
    protected WorldRegistry registry;

    @Autowired
    protected RealtimePublisher publisher;

    @Value("${neurorobot.public-base-url}")
    private String publicBaseUrl;

    /** An admin of a test: the row id and the raw value of the cookie {@code nr_admin}. */
    protected record Admin(UUID id, String token) {
    }

    /** A session of a test with its admin. */
    protected record Lesson(Admin admin, UUID id, String code) {
    }

    /** A joined pupil: ids and the raw value of the cookie {@code nr_player}. */
    protected record Player(UUID id, UUID sessionId, String token) {
    }

    /** A wait condition that may call the server. */
    protected interface Check {
        boolean test() throws Exception;
    }

    /** A CSRF token for the double-submit check (cookie and header). */
    protected String csrf;

    /** The model installed for each pupil by {@link #installModel}. */
    protected final Map<UUID, UUID> modelOf = new ConcurrentHashMap<>();

    private final List<Admin> admins = new ArrayList<>();
    private final List<StompTestClient> clients = new ArrayList<>();

    @BeforeEach
    void prepare() throws Exception {
        csrf = fetchCsrfToken();
        // runs of a test before may still be parked or stopped: start from an idle ticker
        await("an idle ticker", () -> ticker.liveRuns() == 0);
    }

    @AfterEach
    void cleanUp() throws Exception {
        clients.forEach(StompTestClient::close);
        clients.clear();
        try {
            // a run that still ticks must see its rows until it has stopped on its own
            await("the runs of the test to stop", () -> ticker.liveRuns() == 0);
        } finally {
            for (Admin admin : admins) {
                jdbc.update("DELETE FROM game_sessions WHERE admin_id = ?", admin.id());
                jdbc.update("DELETE FROM admin_accounts WHERE id = ?", admin.id());
            }
            admins.clear();
        }
    }

    // ---- waiting

    /** Polls until the condition holds or {@link #WAIT} seconds passed; the thread parks between polls. */
    protected static void await(String what, Check condition) throws Exception {
        long deadline = System.nanoTime() + WAIT * 1_000_000_000L;
        while (!condition.test()) {
            assertThat(System.nanoTime()).as("waiting for " + what).isLessThan(deadline);
            LockSupport.parkNanos(50_000_000L);
        }
    }

    /** Waits until the status of the attempt row is the given one (JDBC, every 100 ms, at most 20 s). */
    protected void awaitStatus(UUID attemptId, String status) throws Exception {
        long deadline = System.nanoTime() + WAIT * 1_000_000_000L;
        String actual = statusOf(attemptId);
        while (!status.equals(actual)) {
            assertThat(System.nanoTime()).as("waiting for attempt " + attemptId + " to become " + status + ", is " + actual)
                    .isLessThan(deadline);
            LockSupport.parkNanos(100_000_000L);
            actual = statusOf(attemptId);
        }
    }

    protected void awaitSteps(UUID attemptId, int steps) throws Exception {
        await(steps + " recorded steps of " + attemptId, () -> stepCount(attemptId) >= steps);
    }

    // ---- admin

    /** A teacher with a valid cookie; removed after the test. */
    protected Admin newAdmin() {
        UUID id = UUID.randomUUID();
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        jdbc.update("INSERT INTO admin_accounts (id, username, password_hash) VALUES (?, ?, ?)", id, "it-attempts-" + id,
                "not-a-real-hash");
        jdbc.update("INSERT INTO admin_auth_sessions (admin_id, token_hash, expires_at) VALUES (?, ?, ?)", id, sha256(raw),
                Timestamp.from(Instant.now().plus(1, ChronoUnit.HOURS)));
        Admin admin = new Admin(id, raw);
        admins.add(admin);
        return admin;
    }

    private static String sha256(String raw) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    protected HttpResponse<String> adminGet(Admin who, String path) throws IOException, InterruptedException {
        return http.send(HttpRequest.newBuilder(uri(path)).header("Cookie", "nr_admin=" + who.token()).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    protected HttpResponse<String> adminPost(Admin who, String path, String body) throws IOException, InterruptedException {
        return http.send(HttpRequest.newBuilder(uri(path)).header("Content-Type", "application/json")
                .header("Cookie", "nr_admin=" + who.token() + "; XSRF-TOKEN=" + csrf).header("X-XSRF-TOKEN", csrf)
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    /** A new robotics session of the admin, in the LOBBY. */
    protected Lesson newLesson(Admin who) throws Exception {
        HttpResponse<String> response = adminPost(who, SESSIONS, "{\"commandId\":\"" + UUID.randomUUID()
                + "\",\"worldKey\":\"robotics\",\"worldVersion\":\"1.0.0\"}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        JsonNode session = tree(response).path("session");
        return new Lesson(who, UUID.fromString(session.path("id").asString()), session.path("code").asString());
    }

    /** A new session of a new admin. */
    protected Lesson newLesson() throws Exception {
        return newLesson(newAdmin());
    }

    protected long sessionVersion(UUID sessionId) {
        Long version = jdbc.queryForObject("SELECT state_version FROM game_sessions WHERE id = ?", Long.class, sessionId);
        return version;
    }

    /** Sends start, resume, finish or cancel with the current version and expects 200. */
    protected void command(Lesson lesson, String action) throws Exception {
        HttpResponse<String> response = adminPost(lesson.admin(), SESSIONS + "/" + lesson.id() + "/" + action,
                "{\"commandId\":\"" + UUID.randomUUID() + "\",\"expectedStateVersion\":" + sessionVersion(lesson.id()) + "}");
        assertThat(response.statusCode()).as(action + ": " + response.body()).isEqualTo(200);
    }

    protected void startSession(Lesson lesson) throws Exception {
        command(lesson, "start");
    }

    protected void pause(Lesson lesson) throws Exception {
        HttpResponse<String> response = adminPost(lesson.admin(), SESSIONS + "/" + lesson.id() + "/pause",
                "{\"commandId\":\"" + UUID.randomUUID() + "\",\"expectedStateVersion\":" + sessionVersion(lesson.id()) + "}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    }

    protected void unlockStageTwo(Lesson lesson) throws Exception {
        HttpResponse<String> response = adminPost(lesson.admin(), SESSIONS + "/" + lesson.id() + "/unlock",
                "{\"commandId\":\"" + UUID.randomUUID() + "\",\"expectedStateVersion\":" + sessionVersion(lesson.id())
                        + ",\"stage\":2}");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    }

    // ---- pupils

    private static String nextAddress() {
        int n = ADDRESSES.incrementAndGet();
        return "10.9." + (n / 250) + "." + (n % 250 + 1);
    }

    /** Joins the session from a client address of its own and asserts 201. */
    protected Player join(Lesson lesson, String alias) throws Exception {
        String body = "{\"commandId\":\"" + UUID.randomUUID() + "\",\"sessionCode\":\"" + lesson.code() + "\",\"alias\":\"" + alias
                + "\",\"robotName\":\"Bolt\",\"avatar\":{\"bodyColor\":\"SKY\",\"eyeStyle\":\"ROUND\",\"detail\":\"NONE\"}}";
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(uri("/api/v1/join"))
                .header("Content-Type", "application/json").header("X-Forwarded-For", nextAddress())
                .header("Cookie", "XSRF-TOKEN=" + csrf).header("X-XSRF-TOKEN", csrf)
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        JsonNode joined = tree(response);
        String token = null;
        for (String header : response.headers().allValues("Set-Cookie")) {
            Matcher matcher = PLAYER_COOKIE.matcher(header);
            if (matcher.find()) {
                token = matcher.group(1);
            }
        }
        assertThat(token).as("nr_player cookie").isNotNull();
        return new Player(UUID.fromString(joined.path("participantId").asString()),
                UUID.fromString(joined.path("sessionId").asString()), token);
    }

    /** Joins and installs the model: revision 2, origin ARCHITECTURE, child of the INITIAL one, made current. */
    protected Player join(Lesson lesson, String alias, ReferenceModels.Built model) throws Exception {
        Player player = join(lesson, alias);
        installModel(player, model);
        return player;
    }

    protected UUID installModel(Player player, ReferenceModels.Built model) {
        UUID initial = jdbc.queryForObject("SELECT current_model_id FROM participant_state WHERE participant_id = ?", UUID.class,
                player.id());
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO model_versions (id, participant_id, parent_model_id, revision, stage_no, origin, architecture, "
                        + "parameters, parameters_sha256) VALUES (?, ?, ?, 2, 1, 'ARCHITECTURE', ?::jsonb, ?::jsonb, ?)",
                id, player.id(), initial, JSON.writeValueAsString(model.architecture()),
                JSON.writeValueAsString(model.parameters()), validator.computeHash(model.parameters()));
        jdbc.update("UPDATE participant_state SET current_model_id = ? WHERE participant_id = ?", id, player.id());
        modelOf.put(player.id(), id);
        return id;
    }

    protected HttpResponse<String> playerGet(Player player, String path) throws IOException, InterruptedException {
        return http.send(HttpRequest.newBuilder(uri(path)).header("Cookie", "nr_player=" + player.token()).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    protected HttpResponse<String> playerPost(Player player, String path, String body) throws IOException, InterruptedException {
        return http.send(HttpRequest.newBuilder(uri(path)).header("Content-Type", "application/json")
                .header("Cookie", "nr_player=" + player.token() + "; XSRF-TOKEN=" + csrf).header("X-XSRF-TOKEN", csrf)
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    /** Sends the start command; the answer is not checked. */
    protected HttpResponse<String> startRaw(Player player, UUID commandId, long expectedStateVersion) throws Exception {
        return playerPost(player, PLAYER + "/attempts",
                "{\"commandId\":\"" + commandId + "\",\"expectedStateVersion\":" + expectedStateVersion + "}");
    }

    /** Starts an attempt with the current participant version and asserts 201; returns the attempt id. */
    protected UUID startAttempt(Player player) throws Exception {
        HttpResponse<String> response = startRaw(player, UUID.randomUUID(), participantVersion(player.id()));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return UUID.fromString(tree(response).path("attempt").path("id").asString());
    }

    protected static JsonNode tree(HttpResponse<String> response) {
        return JSON.readTree(response.body());
    }

    /** Asserts the status and the problem code of an answer. */
    protected static void assertProblem(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat(response.headers().firstValue("Content-Type").orElse("")).startsWith("application/problem+json");
        assertThat(tree(response).path("code").asString()).as(response.body()).isEqualTo(code);
    }

    // ---- database

    protected long participantVersion(UUID participantId) {
        Long version = jdbc.queryForObject("SELECT state_version FROM participant_state WHERE participant_id = ?", Long.class,
                participantId);
        return version;
    }

    protected int balance(UUID participantId) {
        Integer balance = jdbc.queryForObject("SELECT wallet_balance FROM participant_state WHERE participant_id = ?",
                Integer.class, participantId);
        return balance;
    }

    protected String statusOf(UUID attemptId) {
        List<String> rows = jdbc.queryForList("SELECT status FROM attempts WHERE id = ?", String.class, attemptId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    protected int stepCount(UUID attemptId) {
        Integer count = jdbc.queryForObject("SELECT count(*) FROM attempt_steps WHERE attempt_id = ?", Integer.class, attemptId);
        return count;
    }

    protected int attemptsUsed(UUID participantId, int stage) {
        Integer used = jdbc.queryForObject("SELECT attempts_used FROM stage_progress WHERE participant_id = ? AND stage_no = ?",
                Integer.class, participantId, stage);
        return used;
    }

    protected int attemptRows(UUID participantId) {
        Integer rows = jdbc.queryForObject("SELECT count(*) FROM attempts WHERE participant_id = ?", Integer.class, participantId);
        return rows;
    }

    protected UUID activeAttemptId(UUID participantId) {
        return jdbc.queryForObject("SELECT active_attempt_id FROM participant_state WHERE participant_id = ?", UUID.class,
                participantId);
    }

    protected Map<String, Object> attemptRow(UUID attemptId) {
        return jdbc.queryForMap("SELECT * FROM attempts WHERE id = ?", attemptId);
    }

    protected List<String> journalTypes(UUID participantId) {
        return jdbc.queryForList("SELECT event_type FROM game_events WHERE participant_id = ? ORDER BY id", String.class,
                participantId);
    }

    protected static void assertNumber(Object actual, String expected) {
        assertThat(actual).isInstanceOf(BigDecimal.class);
        assertThat((BigDecimal) actual).isEqualByComparingTo(expected);
    }

    // ---- the plain run

    private final GreedySimulationRunner plainRunner = new GreedySimulationRunner(new DenseNetwork());

    /** The attempt's world. */
    protected WorldAdapter worldOf(UUID attemptId) {
        Map<String, Object> row = attemptRow(attemptId);
        return registry.get((String) row.get("world_key"), (String) row.get("world_version"));
    }

    /** The run of the attempt played from scratch with the frozen model, seed and world of its row (no database writes). */
    protected List<SimulationStep> plainRun(UUID participantId, UUID attemptId) {
        Map<String, Object> row = attemptRow(attemptId);
        WorldAdapter world = worldOf(attemptId);
        ModelSnapshot model = modelQuery.snapshot(participantId, (UUID) row.get("model_id"));
        int stage = (Integer) row.get("stage_no");
        SimulationState state = plainRunner.start(world, (Long) row.get("environment_seed"), stage);
        List<SimulationStep> steps = new ArrayList<>();
        while (!state.environment().ended()) {
            SimulationStep step = plainRunner.advance(world, model, state);
            steps.add(step);
            state = step.after();
        }
        return steps;
    }

    /** The stored rows of the steps, in order. */
    protected List<Map<String, Object>> storedSteps(UUID attemptId) {
        return jdbc.queryForList("SELECT step_no, observation::text AS observation, action, q_values::text AS q_values, reward, "
                + "resulting_state::text AS resulting_state, events::text AS events, mistakes_delta FROM attempt_steps "
                + "WHERE attempt_id = ? ORDER BY step_no", attemptId);
    }

    protected static double[] doubles(JsonNode array) {
        return JSON.treeToValue(array, double[].class);
    }

    protected static BigDecimal money4(double value) {
        return BigDecimal.valueOf(value).setScale(4, RoundingMode.HALF_UP);
    }

    /** Asserts that the numbers have the same bits, one by one. */
    protected static void assertSameBits(double[] actual, double[] expected, String what) {
        assertThat(actual).as(what + " length").hasSameSizeAs(expected);
        for (int i = 0; i < expected.length; i++) {
            assertThat(Double.doubleToLongBits(actual[i])).as("%s[%d]: %s vs %s", what, i, actual[i], expected[i])
                    .isEqualTo(Double.doubleToLongBits(expected[i]));
        }
    }

    /** Asserts that the stored steps of the attempt are the plain run, bit for bit; returns the number of steps. */
    protected int assertStoredStepsAreThePlainRun(UUID participantId, UUID attemptId) {
        List<SimulationStep> plain = plainRun(participantId, attemptId);
        List<Map<String, Object>> stored = storedSteps(attemptId);
        assertThat(stored).as("stored steps").hasSameSizeAs(plain);
        for (int i = 0; i < plain.size(); i++) {
            SimulationStep expected = plain.get(i);
            Map<String, Object> actual = stored.get(i);
            String at = "step " + (i + 1);
            assertThat(actual.get("step_no")).as(at).isEqualTo(i + 1);
            assertThat(actual.get("action")).as(at + " action").isEqualTo(expected.action());
            assertSameBits(doubles(JSON.readTree((String) actual.get("observation"))), expected.observation(), at + " observation");
            assertSameBits(doubles(JSON.readTree((String) actual.get("q_values"))), expected.qValues(), at + " Q-values");
            assertThat((BigDecimal) actual.get("reward")).as(at + " reward").isEqualByComparingTo(money4(expected.reward()));
            assertThat(JSON.readTree((String) actual.get("events"))).as(at + " events")
                    .isEqualTo(JSON.valueToTree(expected.outcomes()));
            assertThat(JSON.readTree((String) actual.get("resulting_state"))).as(at + " state")
                    .isEqualTo(JSON.valueToTree(expected.after().environment()));
            assertThat(actual.get("mistakes_delta")).as(at + " mistakes").isEqualTo(expected.mistakeDelta());
        }
        return plain.size();
    }

    // ---- rows by JDBC

    /**
     * Inserts a RUNNING attempt of the pupil on stage 1, attempt number 1, with the first {@code doneSteps} steps of the
     * plain run stored exactly as the ticker stores them, and makes it the pupil's active attempt. The ticker has never
     * seen it. Returns the attempt id.
     */
    protected UUID insertRunningAttempt(Player player, int doneSteps) {
        UUID attemptId = UUID.randomUUID();
        WorldAdapter world = registry.get("robotics", "1.0.0");
        long seed = world.createChallengeSeed(0L, 1, 1);
        ModelSnapshot model = modelQuery.snapshot(player.id(), modelOf.get(player.id()));
        SimulationState state = plainRunner.start(world, seed, 1);
        jdbc.update("INSERT INTO attempts (id, participant_id, stage_no, attempt_no, model_id, world_key, world_version, "
                        + "environment_seed, environment_digest, command_id, status, started_at, current_state) "
                        + "VALUES (?, ?, 1, 1, ?, 'robotics', '1.0.0', ?, ?, ?, 'RUNNING', now(), ?::jsonb)",
                attemptId, player.id(), model.id(), seed, world.environmentDigest(seed, 1), UUID.randomUUID(),
                JSON.writeValueAsString(state.environment()));
        for (int i = 0; i < doneSteps; i++) {
            SimulationStep step = plainRunner.advance(world, model, state);
            jdbc.update("INSERT INTO attempt_steps (attempt_id, step_no, observation, action, q_values, reward, resulting_state, "
                            + "events, mistakes_delta) VALUES (?, ?, ?::jsonb, ?, ?::jsonb, ?, ?::jsonb, ?::jsonb, ?)",
                    attemptId, step.stepNo(), JSON.writeValueAsString(step.observation()), step.action(),
                    JSON.writeValueAsString(step.qValues()), money4(step.reward()),
                    JSON.writeValueAsString(step.after().environment()), JSON.writeValueAsString(step.outcomes()),
                    step.mistakeDelta());
            // the rounded sum is what the ticker would have stored and restored
            state = new SimulationState(step.after().environment(), step.after().stepNo(), step.after().collisions(),
                    step.after().dangerousDecisions(), step.after().otherMistakes(), step.after().bonusesCollected(),
                    money4(step.after().rewardSum()).doubleValue());
        }
        jdbc.update("UPDATE attempts SET current_state = ?::jsonb, steps = ?, mistakes = ?, collisions = ?, dangerous_decisions = ?, "
                        + "other_mistakes = ?, bonuses_collected = ?, reward_sum = ? WHERE id = ?",
                JSON.writeValueAsString(state.environment()), state.stepNo(),
                state.collisions() + state.dangerousDecisions() + state.otherMistakes(), state.collisions(),
                state.dangerousDecisions(), state.otherMistakes(), state.bonusesCollected(), money4(state.rewardSum()), attemptId);
        jdbc.update("UPDATE stage_progress SET attempts_used = 1 WHERE participant_id = ? AND stage_no = 1", player.id());
        jdbc.update("UPDATE participant_state SET active_attempt_id = ? WHERE participant_id = ?", attemptId, player.id());
        return attemptId;
    }

    /** Inserts a bare attempt row (no steps, no active pointer); a RUNNING row has no end, a FAILURE row ended in a LOOP. */
    protected UUID insertBareAttempt(Player player, int attemptNo, String status) {
        UUID attemptId = UUID.randomUUID();
        WorldAdapter world = registry.get("robotics", "1.0.0");
        long seed = world.createChallengeSeed(0L, 1, 1);
        boolean running = "RUNNING".equals(status);
        jdbc.update("INSERT INTO attempts (id, participant_id, stage_no, attempt_no, model_id, world_key, world_version, "
                        + "environment_seed, environment_digest, command_id, status, end_reason, started_at, finished_at, "
                        + "current_state, combined_score) VALUES (?, ?, 1, ?, ?, 'robotics', '1.0.0', ?, ?, ?, ?, ?, now(), ?, "
                        + "?::jsonb, ?)",
                attemptId, player.id(), attemptNo, modelOf.getOrDefault(player.id(), currentModelOf(player.id())), seed,
                world.environmentDigest(seed, 1), UUID.randomUUID(), status, running ? null : "LOOP",
                running ? null : Timestamp.from(Instant.now()),
                JSON.writeValueAsString(world.initialState(seed, 1, ua.nure.neurorobot.worlds.sdk.RunMode.SCORED)),
                running ? null : new BigDecimal("0.000"));
        return attemptId;
    }

    private UUID currentModelOf(UUID participantId) {
        return jdbc.queryForObject("SELECT current_model_id FROM participant_state WHERE participant_id = ?", UUID.class,
                participantId);
    }

    // ---- realtime

    /** Connects a STOMP client of the pupil (cookie and origin of the application). */
    protected StompTestClient connect(Player player) throws Exception {
        URI base = URI.create(publicBaseUrl.trim());
        String origin = base.getScheme() + "://" + base.getRawAuthority();
        StompTestClient client = StompTestClient.connect("ws://localhost:" + uri("/").getPort() + "/ws?role=player",
                "nr_player=" + player.token(), origin);
        clients.add(client);
        return client;
    }

    /**
     * Subscribes to the pupil's queue and waits until the subscription is live: probe messages go out until one arrives,
     * then they are drained. Frames of the destination arrive in the returned queue.
     */
    protected BlockingQueue<Frame> subscribeLive(StompTestClient client, Player player, String destination)
            throws InterruptedException {
        BlockingQueue<Frame> frames = client.subscribe(destination);
        RealtimeMessage probe = new RealtimeMessage(player.sessionId(), Set.of(Audience.PLAYER), player.id(), PROBE,
                Map.of("probe", true));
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

    /** The next frame that is not a probe, within {@link #WAIT} seconds. */
    protected static Frame nextFrame(BlockingQueue<Frame> frames) throws InterruptedException {
        long deadline = System.nanoTime() + WAIT * 1_000_000_000L;
        while (System.nanoTime() < deadline) {
            Frame frame = frames.poll(1, TimeUnit.SECONDS);
            if (frame != null && !PROBE.equals(frame.headers().getFirst("event-type"))) {
                return frame;
            }
        }
        throw new AssertionError("no frame within " + WAIT + " s");
    }
}
