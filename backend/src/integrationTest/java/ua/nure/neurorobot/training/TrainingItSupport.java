package ua.nure.neurorobot.training;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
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
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.support.AbstractIT;

/**
 * REST and database helpers of the training integration tests. Everything goes through the public routes: an admin
 * (inserted with a cookie, as the session tests do) creates, starts, pauses, resumes, unlocks and ends a session of
 * {@code robotics 1.0.0}; players join over {@code /api/v1/join} and train over {@code /api/v1/player/train}. Every
 * player has its own client address, so the rate limits of one test never touch another.
 */
public abstract class TrainingItSupport extends AbstractIT {

    /** Upper bound of every wait, in seconds. */
    protected static final long WAIT = 20;

    protected static final String SESSIONS = "/api/v1/admin/sessions";

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final AtomicInteger ADDRESSES = new AtomicInteger();
    private static final Pattern PLAYER_COOKIE = Pattern.compile("nr_player=([^;]+)");
    private static final String AVATAR = "{\"bodyColor\":\"SKY\",\"eyeStyle\":\"ROUND\",\"detail\":\"NONE\"}";

    @Autowired
    protected JdbcTemplate jdbc;

    /** An admin of a test: the row id and the raw value of the cookie {@code nr_admin}. */
    protected record Admin(UUID id, String token) {
    }

    /** A session of a test with the version the next admin command must expect. */
    protected static final class Sess {
        final Admin admin;
        final UUID id;
        final String code;
        long version;

        Sess(Admin admin, UUID id, String code, long version) {
            this.admin = admin;
            this.id = id;
            this.code = code;
            this.version = version;
        }

        public UUID id() {
            return id;
        }
    }

    /** A joined player: ids, the cookie value and the client address of its requests. */
    protected record Player(UUID id, UUID sessionId, String token, String address) {
    }

    /** A wait condition that may call the database or the server. */
    protected interface Check {
        boolean test() throws Exception;
    }

    /** A JSON document read as maps and lists, with a forgiving path navigation. */
    protected static final class Json {

        private final Object value;

        private Json(Object value) {
            this.value = value;
        }

        public Json get(String name) {
            return new Json(value instanceof Map<?, ?> map ? map.get(name) : null);
        }

        public Json at(int index) {
            return new Json(((List<?>) value).get(index));
        }

        public int size() {
            return value instanceof List<?> list ? list.size() : ((Map<?, ?>) value).size();
        }

        public boolean has(String name) {
            return value instanceof Map<?, ?> map && map.containsKey(name);
        }

        public boolean isNull() {
            return value == null;
        }

        public String text() {
            return value == null ? null : String.valueOf(value);
        }

        public long number() {
            return ((Number) value).longValue();
        }

        public double decimal() {
            return ((Number) value).doubleValue();
        }

        public boolean bool() {
            return (Boolean) value;
        }

        public UUID uuid() {
            return UUID.fromString(text());
        }

        @Override
        public String toString() {
            return String.valueOf(value);
        }
    }

    protected Admin admin;
    protected String csrf;

    private final List<Admin> admins = new ArrayList<>();

    @BeforeEach
    void createTrainingAdmin() throws Exception {
        csrf = fetchCsrfToken();
        admin = newAdmin();
    }

    // ---- admins and sessions

    protected Admin newAdmin() {
        UUID id = UUID.randomUUID();
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        jdbc.update("INSERT INTO admin_accounts (id, username, password_hash) VALUES (?, ?, ?)",
                id, "it-training-" + id, "not-a-real-hash");
        jdbc.update("INSERT INTO admin_auth_sessions (admin_id, token_hash, expires_at) VALUES (?, ?, ?)",
                id, sha256(raw), Timestamp.from(Instant.now().plus(1, ChronoUnit.HOURS)));
        Admin created = new Admin(id, raw);
        admins.add(created);
        return created;
    }

    protected static String sha256(String raw) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Waits until no job of the admins' sessions is RUNNING, then deletes the sessions and the admins. */
    @AfterEach
    void deleteTrainingRows() throws Exception {
        for (Admin created : admins) {
            long deadline = System.nanoTime() + WAIT * 1_000_000_000L;
            while (System.nanoTime() < deadline && runningJobsOf(created) > 0) {
                LockSupport.parkNanos(50_000_000L);
            }
            jdbc.update("DELETE FROM game_sessions WHERE admin_id = ?", created.id());
            jdbc.update("DELETE FROM admin_accounts WHERE id = ?", created.id());
        }
        admins.clear();
    }

    private long runningJobsOf(Admin who) {
        return jdbc.queryForObject("SELECT count(*) FROM training_jobs j JOIN participants p ON p.id = j.participant_id "
                + "JOIN game_sessions s ON s.id = p.session_id WHERE s.admin_id = ? AND j.status = 'RUNNING'", Long.class, who.id());
    }

    protected Sess newSession() throws IOException, InterruptedException {
        return newSession(admin);
    }

    protected Sess newSession(Admin who) throws IOException, InterruptedException {
        String body = "{\"commandId\":\"" + UUID.randomUUID() + "\",\"worldKey\":\"robotics\",\"worldVersion\":\"1.0.0\"}";
        HttpResponse<String> response = adminPost(who, SESSIONS, body);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        Json session = json(response.body()).get("session");
        return new Sess(who, session.get("id").uuid(), session.get("code").text(), session.get("version").number());
    }

    /** Sends start, resume, finish or cancel and expects 200. */
    protected void command(Sess session, String action) throws IOException, InterruptedException {
        String body = "{\"commandId\":\"" + UUID.randomUUID() + "\",\"expectedStateVersion\":" + session.version + "}";
        adopt(session, adminPost(session.admin, SESSIONS + "/" + session.id + "/" + action, body));
    }

    protected void start(Sess session) throws IOException, InterruptedException {
        command(session, "start");
    }

    protected void pauseSession(Sess session) throws IOException, InterruptedException {
        String body = "{\"commandId\":\"" + UUID.randomUUID() + "\",\"expectedStateVersion\":" + session.version + "}";
        adopt(session, adminPost(session.admin, SESSIONS + "/" + session.id + "/pause", body));
    }

    protected void resumeSession(Sess session) throws IOException, InterruptedException {
        command(session, "resume");
    }

    protected void unlockStage2(Sess session) throws IOException, InterruptedException {
        String body = "{\"commandId\":\"" + UUID.randomUUID() + "\",\"expectedStateVersion\":" + session.version + ",\"stage\":2}";
        adopt(session, adminPost(session.admin, SESSIONS + "/" + session.id + "/unlock", body));
    }

    private static void adopt(Sess session, HttpResponse<String> response) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        session.version = json(response.body()).get("version").number();
    }

    protected HttpResponse<String> adminPost(Admin who, String path, String body) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(uri(path)).header("Content-Type", "application/json")
                .header("Cookie", "nr_admin=" + who.token() + "; XSRF-TOKEN=" + csrf).header("X-XSRF-TOKEN", csrf)
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    protected HttpResponse<String> adminGet(Admin who, String path) throws IOException, InterruptedException {
        return http.send(HttpRequest.newBuilder(uri(path)).header("Cookie", "nr_admin=" + who.token()).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    // ---- players

    protected static String nextAddress() {
        int n = ADDRESSES.incrementAndGet();
        return "10.31." + (n / 250) + "." + (n % 250 + 1);
    }

    /** Joins a session (in the lobby or later) and expects 201. */
    protected Player join(Sess session, String alias) throws IOException, InterruptedException {
        String address = nextAddress();
        String body = "{\"commandId\":\"" + UUID.randomUUID() + "\",\"sessionCode\":\"" + session.code + "\",\"alias\":\"" + alias
                + "\",\"robotName\":\"Bolt\",\"avatar\":" + AVATAR + "}";
        HttpResponse<String> response = playerRequest(address, "POST", "/api/v1/join", body, null);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        Json answer = json(response.body());
        String token = null;
        for (String header : response.headers().allValues("Set-Cookie")) {
            Matcher matcher = PLAYER_COOKIE.matcher(header);
            if (matcher.find()) {
                token = matcher.group(1);
            }
        }
        assertThat(token).as("nr_player cookie").isNotNull();
        return new Player(answer.get("participantId").uuid(), answer.get("sessionId").uuid(), token, address);
    }

    protected HttpResponse<String> playerGet(Player player, String path) throws IOException, InterruptedException {
        return playerRequest(player.address(), "GET", path, null, player.token());
    }

    protected HttpResponse<String> playerPost(Player player, String path, String body) throws IOException, InterruptedException {
        return playerRequest(player.address(), "POST", path, body, player.token());
    }

    private HttpResponse<String> playerRequest(String address, String method, String path, String body, String token)
            throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path)).header("X-Forwarded-For", address);
        StringBuilder cookie = new StringBuilder();
        if (token != null) {
            cookie.append("nr_player=").append(token);
        }
        if ("POST".equals(method)) {
            if (cookie.length() > 0) {
                cookie.append("; ");
            }
            cookie.append("XSRF-TOKEN=").append(csrf);
            request.header("X-XSRF-TOKEN", csrf).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body == null ? "" : body));
        } else {
            request.GET();
        }
        if (cookie.length() > 0) {
            request.header("Cookie", cookie.toString());
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    /** The player's snapshot (200). */
    protected Json snapshot(Player player) throws IOException, InterruptedException {
        HttpResponse<String> response = playerGet(player, "/api/v1/player/me/snapshot");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return json(response.body());
    }

    protected long version(Player player) throws IOException, InterruptedException {
        return snapshot(player).get("version").number();
    }

    protected static String trainBody(UUID commandId, long version, String packKey, String strategy) {
        return "{\"commandId\":\"" + commandId + "\",\"expectedStateVersion\":" + version + ",\"packKey\":\"" + packKey
                + "\",\"strategy\":\"" + strategy + "\"}";
    }

    /** POST /player/train with the player's current version and a fresh command id. */
    protected HttpResponse<String> train(Player player, String packKey, String strategy) throws IOException, InterruptedException {
        return playerPost(player, "/api/v1/player/train", trainBody(UUID.randomUUID(), version(player), packKey, strategy));
    }

    /** Starts a job and expects 202; returns the answer body. */
    protected Json startJob(Player player, String packKey, String strategy) throws IOException, InterruptedException {
        HttpResponse<String> response = train(player, packKey, strategy);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(202);
        return json(response.body());
    }

    /** Starts a job and returns its id. */
    protected UUID startJobId(Player player, String packKey, String strategy) throws IOException, InterruptedException {
        return startJob(player, packKey, strategy).get("job").get("id").uuid();
    }

    // ---- JSON

    protected static Json json(String body) {
        return new Json(MAPPER.readValue(body, Object.class));
    }

    protected static Json problem(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        Json problem = json(response.body());
        assertThat(problem.get("code").text()).as(response.body()).isEqualTo(code);
        return problem;
    }

    protected static Object parseJson(String text) {
        return MAPPER.readValue(text, Object.class);
    }

    // ---- database

    protected String jobStatus(UUID jobId) {
        return jdbc.queryForObject("SELECT status FROM training_jobs WHERE id = ?", String.class, jobId);
    }

    protected Map<String, Object> jobRow(UUID jobId) {
        return jdbc.queryForMap("SELECT * FROM training_jobs WHERE id = ?", jobId);
    }

    protected List<Map<String, Object>> episodeRows(UUID jobId) {
        return jdbc.queryForList("SELECT episode_no, total_reward, steps, success FROM training_episode_summaries "
                + "WHERE job_id = ? ORDER BY episode_no", jobId);
    }

    protected int completedEpisodes(UUID jobId) {
        return jdbc.queryForObject("SELECT completed_episodes FROM training_jobs WHERE id = ?", Integer.class, jobId);
    }

    protected long jobCount(UUID participantId) {
        return jdbc.queryForObject("SELECT count(*) FROM training_jobs WHERE participant_id = ?", Long.class, participantId);
    }

    protected long purchaseCount(UUID participantId) {
        return jdbc.queryForObject("SELECT count(*) FROM purchases WHERE participant_id = ?", Long.class, participantId);
    }

    protected int balance(Player player) {
        return jdbc.queryForObject("SELECT wallet_balance FROM participant_state WHERE participant_id = ?", Integer.class,
                player.id());
    }

    protected UUID activeJob(Player player) {
        return jdbc.queryForObject("SELECT active_training_job_id FROM participant_state WHERE participant_id = ?", UUID.class,
                player.id());
    }

    protected UUID currentModel(Player player) {
        return jdbc.queryForObject("SELECT current_model_id FROM participant_state WHERE participant_id = ?", UUID.class, player.id());
    }

    protected long stateVersionInDb(Player player) {
        return jdbc.queryForObject("SELECT state_version FROM participant_state WHERE participant_id = ?", Long.class, player.id());
    }

    protected long countModels(Player player, String origin) {
        return jdbc.queryForObject("SELECT count(*) FROM model_versions WHERE participant_id = ? AND origin = ?", Long.class,
                player.id(), origin);
    }

    protected List<String> journalTypes(Player player) {
        return jdbc.queryForList("SELECT event_type FROM game_events WHERE participant_id = ? ORDER BY id", String.class,
                player.id());
    }

    protected long refundRows(UUID jobId) {
        return jdbc.queryForObject("SELECT count(*) FROM wallet_transactions WHERE reason = 'REFUND' AND source_id = ?", Long.class,
                jobId);
    }

    // ---- waiting

    /** Polls until the condition holds or {@link #WAIT} seconds passed; no sleep, the thread parks between polls. */
    protected static void await(String what, Check condition) throws Exception {
        long deadline = System.nanoTime() + WAIT * 1_000_000_000L;
        while (!condition.test()) {
            assertThat(System.nanoTime()).as("waiting for " + what).isLessThan(deadline);
            LockSupport.parkNanos(25_000_000L);
        }
    }

    protected void awaitStatus(UUID jobId, String... statuses) throws Exception {
        List<String> wanted = List.of(statuses);
        await("job " + jobId + " to be " + wanted, () -> wanted.contains(jobStatus(jobId)));
    }
}
