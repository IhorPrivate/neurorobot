package ua.nure.neurorobot.sessions;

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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.support.AbstractIT;

/**
 * Base of the session integration tests. Every test instance gets its own admin (an {@code admin_accounts} row and an
 * {@code admin_auth_sessions} row holding the SHA-256 of a random cookie value), so that the rate bucket of a principal
 * (120 per minute) and the one-live-session rule of the admin are never shared between tests. Nothing logs in, and the
 * bootstrapped admin is never used. After each test the sessions of every admin created here are deleted, then the admins.
 */
public abstract class SessionItSupport extends AbstractIT {

    /** The admin routes of sessions. */
    protected static final String SESSIONS = "/api/v1/admin/sessions";

    /** Upper bound of every wait for something that must happen, in seconds. */
    protected static final long WAIT = 20;

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final SecureRandom RANDOM = new SecureRandom();

    @Autowired
    protected JdbcTemplate jdbc;

    /** An admin of a test: the row id and the raw value of the cookie {@code nr_admin}. */
    protected record Admin(UUID id, String token) {
    }

    /** What the create route answered. */
    protected record Created(UUID id, long version, String code, String screenToken, String screenUrl, String joinUrl) {
    }

    /** A wait condition that may call the server. */
    protected interface Check {
        boolean test() throws Exception;
    }

    /** A JSON document read as maps and lists, with a forgiving path navigation. */
    public static final class Json {

        private final Object value;

        private Json(Object value) {
            this.value = value;
        }

        /** The member of an object; a missing member is null. */
        public Json get(String name) {
            return new Json(value instanceof Map<?, ?> map ? map.get(name) : null);
        }

        /** The element of an array. */
        public Json at(int index) {
            return new Json(((List<?>) value).get(index));
        }

        /** The elements of an array. */
        public List<Json> items() {
            List<Json> items = new ArrayList<>();
            for (Object element : (List<?>) value) {
                items.add(new Json(element));
            }
            return items;
        }

        public boolean has(String name) {
            return value instanceof Map<?, ?> map && map.containsKey(name);
        }

        public boolean isNull() {
            return value == null;
        }

        public int size() {
            return value instanceof List<?> list ? list.size() : ((Map<?, ?>) value).size();
        }

        public String text() {
            return value == null ? null : String.valueOf(value);
        }

        public long number() {
            return ((Number) value).longValue();
        }

        public boolean bool() {
            return (Boolean) value;
        }

        /** The value as plain Java (maps, lists, strings, numbers). */
        public Object raw() {
            return value;
        }

        @Override
        public String toString() {
            return String.valueOf(value);
        }
    }

    /** The admin of the test. */
    protected Admin admin;

    /** A CSRF token for the double-submit check (cookie and header). */
    protected String csrf;

    private final List<Admin> admins = new ArrayList<>();

    @BeforeEach
    void createAdmin() throws Exception {
        csrf = fetchCsrfToken();
        admin = newAdmin();
    }

    @AfterEach
    void deleteAdmins() {
        for (Admin created : admins) {
            jdbc.update("DELETE FROM game_sessions WHERE admin_id = ?", created.id());
            jdbc.update("DELETE FROM admin_accounts WHERE id = ?", created.id());
        }
        admins.clear();
    }

    /** Another admin with a valid cookie; removed after the test. */
    protected Admin newAdmin() {
        UUID id = UUID.randomUUID();
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        jdbc.update("INSERT INTO admin_accounts (id, username, password_hash) VALUES (?, ?, ?)",
                id, "it-sessions-" + id, "not-a-real-hash");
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

    // ---- HTTP

    protected HttpResponse<String> adminGet(String path) throws IOException, InterruptedException {
        return adminGet(admin, path);
    }

    protected HttpResponse<String> adminGet(Admin who, String path) throws IOException, InterruptedException {
        return http.send(HttpRequest.newBuilder(uri(path)).header("Cookie", "nr_admin=" + who.token()).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    protected HttpResponse<String> adminPost(String path, String body) throws IOException, InterruptedException {
        return adminPost(admin, path, body);
    }

    protected HttpResponse<String> adminPost(Admin who, String path, String body) throws IOException, InterruptedException {
        return http.send(postRequest(who, path, body, true), HttpResponse.BodyHandlers.ofString());
    }

    /** A POST with the admin cookie but neither the CSRF cookie nor the CSRF header. */
    protected HttpResponse<String> adminPostWithoutCsrf(String path, String body) throws IOException, InterruptedException {
        return http.send(postRequest(admin, path, body, false), HttpResponse.BodyHandlers.ofString());
    }

    protected CompletableFuture<HttpResponse<String>> adminPostAsync(Admin who, String path, String body) {
        return http.sendAsync(postRequest(who, path, body, true), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest postRequest(Admin who, String path, String body, boolean withCsrf) {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (withCsrf) {
            request.header("Cookie", "nr_admin=" + who.token() + "; XSRF-TOKEN=" + csrf).header("X-XSRF-TOKEN", csrf);
        } else {
            request.header("Cookie", "nr_admin=" + who.token());
        }
        return request.build();
    }

    /** A GET with the screen cookie {@code nr_screen}. */
    protected HttpResponse<String> screenGet(String path, String rawScreenToken) throws IOException, InterruptedException {
        return http.send(HttpRequest.newBuilder(uri(path)).header("Cookie", "nr_screen=" + rawScreenToken).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    // ---- JSON

    protected static Json json(String body) {
        return new Json(MAPPER.readValue(body, Object.class));
    }

    protected static String createBody(UUID commandId, String worldKey, String worldVersion) {
        return "{\"commandId\":\"" + commandId + "\",\"worldKey\":\"" + worldKey + "\",\"worldVersion\":\"" + worldVersion + "\"}";
    }

    protected static String commandBody(UUID commandId, long expectedStateVersion) {
        return "{\"commandId\":\"" + commandId + "\",\"expectedStateVersion\":" + expectedStateVersion + "}";
    }

    protected static String pauseBody(UUID commandId, long expectedStateVersion, String message) {
        return "{\"commandId\":\"" + commandId + "\",\"expectedStateVersion\":" + expectedStateVersion
                + (message == null ? "" : ",\"message\":\"" + message + "\"") + "}";
    }

    protected static String unlockBody(UUID commandId, long expectedStateVersion, int stage) {
        return "{\"commandId\":\"" + commandId + "\",\"expectedStateVersion\":" + expectedStateVersion + ",\"stage\":" + stage + "}";
    }

    // ---- session commands

    /** Creates a robotics session through the route. */
    protected Created newSession() throws IOException, InterruptedException {
        return newSession(admin);
    }

    protected Created newSession(Admin who) throws IOException, InterruptedException {
        HttpResponse<String> response = adminPost(who, SESSIONS, createBody(UUID.randomUUID(), "robotics", "1.0.0"));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        Json body = json(response.body());
        Json session = body.get("session");
        return new Created(UUID.fromString(session.get("id").text()), session.get("version").number(),
                session.get("code").text(), body.get("screenToken").text(), body.get("screenUrl").text(),
                body.get("joinUrl").text());
    }

    /** Sends one of start, resume, finish, cancel with a fresh command id. */
    protected HttpResponse<String> command(Admin who, UUID sessionId, String action, long expectedStateVersion)
            throws IOException, InterruptedException {
        return adminPost(who, SESSIONS + "/" + sessionId + "/" + action, commandBody(UUID.randomUUID(), expectedStateVersion));
    }

    /** Sends the command as the test admin and expects 200; returns the session snapshot. */
    protected Json run(UUID sessionId, String action, long expectedStateVersion) throws IOException, InterruptedException {
        return ok(command(admin, sessionId, action, expectedStateVersion));
    }

    protected Json pause(UUID sessionId, long expectedStateVersion, String message) throws IOException, InterruptedException {
        return ok(adminPost(SESSIONS + "/" + sessionId + "/pause", pauseBody(UUID.randomUUID(), expectedStateVersion, message)));
    }

    protected Json unlock(UUID sessionId, long expectedStateVersion) throws IOException, InterruptedException {
        return ok(adminPost(SESSIONS + "/" + sessionId + "/unlock", unlockBody(UUID.randomUUID(), expectedStateVersion, 2)));
    }

    /** Expects 200 and returns the parsed body. */
    protected static Json ok(HttpResponse<String> response) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return json(response.body());
    }

    /** Expects the status and the problem code; returns the parsed problem. */
    protected static Json problem(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        Json problem = json(response.body());
        assertThat(problem.get("code").text()).as(response.body()).isEqualTo(code);
        return problem;
    }

    // ---- database

    protected long versionInDb(UUID sessionId) {
        return jdbc.queryForObject("SELECT state_version FROM game_sessions WHERE id = ?", Long.class, sessionId);
    }

    protected String statusInDb(UUID sessionId) {
        return jdbc.queryForObject("SELECT status FROM game_sessions WHERE id = ?", String.class, sessionId);
    }

    protected List<String> controlTypes(UUID sessionId) {
        return jdbc.queryForList("SELECT event_type FROM session_control_events WHERE session_id = ? ORDER BY id", String.class, sessionId);
    }

    protected long countControlRows(UUID sessionId, UUID commandId) {
        return jdbc.queryForObject("SELECT count(*) FROM session_control_events WHERE session_id = ? AND command_id = ?",
                Long.class, sessionId, commandId);
    }

    protected List<String> journalTypes(UUID sessionId) {
        return jdbc.queryForList("SELECT event_type FROM game_events WHERE session_id = ? ORDER BY id", String.class, sessionId);
    }

    /** Moves the start of a session and of its running pause into the past, so that the clock facts change without waiting. */
    protected void backdate(UUID sessionId, int seconds) {
        jdbc.update("UPDATE game_sessions SET started_at = started_at - (? * interval '1 second'), "
                + "pause_started_at = pause_started_at - (? * interval '1 second') WHERE id = ?", seconds, seconds, sessionId);
    }

    // ---- waiting

    /** Polls until the condition holds or {@link #WAIT} seconds passed; no sleep, the thread parks between polls. */
    protected static void await(String what, Check condition) throws Exception {
        long deadline = System.nanoTime() + WAIT * 1_000_000_000L;
        while (!condition.test()) {
            assertThat(System.nanoTime()).as("waiting for " + what).isLessThan(deadline);
            LockSupport.parkNanos(50_000_000L);
        }
    }
}
