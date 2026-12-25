package ua.nure.neurorobot.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import ua.nure.neurorobot.auth.config.AuthProperties;
import ua.nure.neurorobot.sessions.SessionItSupport;

/**
 * Rows CT-1 to CT-5 of the plan fix-csrf: the CSRF token of a browser stays valid across authenticated requests.
 *
 * <p>Every request goes through a cookie jar the way a browser does it: the jar stores each cookie of every
 * {@code Set-Cookie}, drops a cookie answered with {@code Max-Age=0}, sends all of them in one {@code Cookie} header,
 * and the header {@code X-XSRF-TOKEN} carries the value the jar holds at that moment (what axios does). The token is
 * fetched once with {@code GET /csrf}. The helpers of the other ITs write the first token by hand on every request and
 * ignore {@code Set-Cookie}, so they cannot see a cookie that the server clears; this class uses them only to prepare a
 * session ({@link SessionItSupport#newSession()}), never for a request that a row asserts on. The jar is written here
 * and not taken from {@code java.net.CookieManager}, because {@code neurorobot.web.cookie-secure} is true and that
 * class does not send a Secure cookie over {@code http://}.
 */
class CsrfCookieJarIT extends SessionItSupport {

    private static final String CSRF = "/api/v1/csrf";
    private static final String LOGIN = "/api/v1/admin/login";
    private static final String LOGOUT = "/api/v1/admin/logout";
    private static final String ME = "/api/v1/admin/me";
    private static final String JOIN = "/api/v1/join";
    private static final String SNAPSHOT = "/api/v1/player/me/snapshot";
    private static final String HEARTBEAT = "/api/v1/player/heartbeat";
    private static final String AVATAR = "{\"bodyColor\":\"SKY\",\"eyeStyle\":\"ROUND\",\"detail\":\"NONE\"}";
    private static final Pattern MAX_AGE_ZERO = Pattern.compile("(?i)(^|;)\\s*max-age=0\\s*(;|$)");
    private static final AtomicInteger ADDRESSES = new AtomicInteger();

    @Autowired
    private AuthProperties auth;

    @AfterEach
    void cleanTeacher() {
        String name = auth.admin().username();
        jdbc.update("DELETE FROM game_sessions WHERE admin_id IN (SELECT id FROM admin_accounts WHERE username = ?)", name);
        jdbc.update("DELETE FROM admin_auth_sessions WHERE admin_id IN (SELECT id FROM admin_accounts WHERE username = ?)", name);
    }

    /** One browser: the cookies it holds, the client address its requests come from, the XSRF-TOKEN cookies it was sent. */
    private final class Jar {

        private final Map<String, String> cookies = new LinkedHashMap<>();
        private final List<String> xsrfSetCookies = new ArrayList<>();
        private final String address;

        private Jar() {
            int n = ADDRESSES.incrementAndGet();
            this.address = "10.11." + (n / 250) + "." + (n % 250 + 1);
        }

        /** The current value of the cookie XSRF-TOKEN, null when the jar holds none. */
        String csrf() {
            return cookies.get("XSRF-TOKEN");
        }

        String cookie(String name) {
            return cookies.get(name);
        }

        /** Calls {@code GET /csrf} once, as the page does; forgets the Set-Cookie of that call. */
        String bootstrap() throws IOException, InterruptedException {
            HttpResponse<String> response = send("GET", CSRF, null);
            assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
            String token = json(response.body()).get("token").text();
            assertThat(csrf()).as("the jar holds the cookie of GET /csrf").isEqualTo(token);
            xsrfSetCookies.clear();
            return token;
        }

        /** A request with the header X-XSRF-TOKEN set from the jar, as axios does. */
        HttpResponse<String> send(String method, String path, String body) throws IOException, InterruptedException {
            return sendWith(method, path, body, csrf());
        }

        /** A request with the given header value; null sends no header. */
        HttpResponse<String> sendWith(String method, String path, String body, String header) throws IOException, InterruptedException {
            HttpRequest.Builder request = HttpRequest.newBuilder(uri(path)).header("X-Forwarded-For", address);
            if (body != null) {
                request.header("Content-Type", "application/json");
            }
            if (header != null) {
                request.header("X-XSRF-TOKEN", header);
            }
            if (!cookies.isEmpty()) {
                List<String> pairs = new ArrayList<>();
                cookies.forEach((name, value) -> pairs.add(name + "=" + value));
                request.header("Cookie", String.join("; ", pairs));
            }
            request.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
            HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            absorb(method + " " + path + " -> " + response.statusCode(), response);
            return response;
        }

        private void absorb(String label, HttpResponse<String> response) {
            for (String setCookie : response.headers().allValues("Set-Cookie")) {
                int equals = setCookie.indexOf('=');
                int semicolon = setCookie.indexOf(';');
                String name = setCookie.substring(0, equals);
                String value = setCookie.substring(equals + 1, semicolon < 0 ? setCookie.length() : semicolon);
                if (name.equals("XSRF-TOKEN")) {
                    xsrfSetCookies.add(label + ": " + setCookie);
                }
                if (value.isEmpty() || MAX_AGE_ZERO.matcher(setCookie).find()) {
                    cookies.remove(name);
                } else {
                    cookies.put(name, value);
                }
            }
        }
    }

    // ---- steps shared by the rows (each asserts its own status)

    private void login(Jar jar) throws IOException, InterruptedException {
        HttpResponse<String> response = jar.send("POST", LOGIN,
                "{\"username\":\"" + auth.admin().username() + "\",\"password\":\"" + auth.admin().password() + "\"}");
        assertThat(response.statusCode()).as("login: " + response.body()).isEqualTo(200);
        assertThat(jar.cookie("nr_admin")).as("the login cookie is in the jar").isNotBlank();
    }

    private UUID createSession(Jar jar) throws IOException, InterruptedException {
        HttpResponse<String> response = jar.send("POST", SESSIONS, createBody(UUID.randomUUID(), "robotics", "1.1.0"));
        assertThat(response.statusCode()).as("create: " + response.body()).isEqualTo(201);
        return UUID.fromString(json(response.body()).get("session").get("id").text());
    }

    private HttpResponse<String> command(Jar jar, UUID sessionId, String action, long expectedStateVersion)
            throws IOException, InterruptedException {
        return jar.send("POST", SESSIONS + "/" + sessionId + "/" + action, commandBody(UUID.randomUUID(), expectedStateVersion));
    }

    private void expectOk(String step, HttpResponse<String> response) {
        assertThat(response.statusCode()).as(step + ": " + response.body()).isEqualTo(200);
    }

    private void expectCsrfRefusal(String step, HttpResponse<String> response) {
        assertThat(response.statusCode()).as(step + ": " + response.body()).isEqualTo(403);
        assertThat(json(response.body()).get("code").text()).as(step).isEqualTo("CSRF_INVALID");
    }

    private void joinAndWork(Jar jar, String sessionCode) throws IOException, InterruptedException {
        String bootstrap = jar.bootstrap();
        HttpResponse<String> joined = jar.send("POST", JOIN, "{\"commandId\":\"" + UUID.randomUUID() + "\",\"sessionCode\":\""
                + sessionCode + "\",\"alias\":\"Pupil" + ADDRESSES.incrementAndGet() + "\",\"robotName\":\"Bolt\",\"avatar\":" + AVATAR + "}");
        assertThat(joined.statusCode()).as("join: " + joined.body()).isEqualTo(201);
        assertThat(jar.cookie("nr_player")).as("the join cookie is in the jar").isNotBlank();
        assertThat(jar.csrf()).as("token after join").isEqualTo(bootstrap);

        expectOk("snapshot", jar.send("GET", SNAPSHOT, null));
        assertThat(jar.csrf()).as("token after snapshot").isEqualTo(bootstrap);

        for (int i = 1; i <= 3; i++) {
            HttpResponse<String> heartbeat = jar.send("POST", HEARTBEAT, null);
            assertThat(heartbeat.statusCode()).as("heartbeat " + i + ": " + heartbeat.body()).isBetween(200, 299);
            assertThat(jar.csrf()).as("token after heartbeat " + i).isEqualTo(bootstrap);
        }
    }

    // red when: the XSRF-TOKEN cookie is cleared or rotated after an authenticated request (the strategy line is removed
    // from SecurityConfig): the jar then has no cookie, no header is sent and create or start answers 403 CSRF_INVALID
    @Test
    void CT1_teacherInOneJar_loginMeCreateStartPause_allPassWithTheBootstrapToken() throws Exception {
        Jar jar = new Jar();
        String bootstrap = jar.bootstrap();

        login(jar);
        assertThat(jar.csrf()).as("token after login").isEqualTo(bootstrap);
        expectOk("me", jar.send("GET", ME, null));
        assertThat(jar.csrf()).as("token after me").isEqualTo(bootstrap);
        UUID sessionId = createSession(jar);
        assertThat(jar.csrf()).as("token after create").isEqualTo(bootstrap);
        expectOk("start", command(jar, sessionId, "start", 0));
        assertThat(jar.csrf()).as("token after start").isEqualTo(bootstrap);
        expectOk("pause", command(jar, sessionId, "pause", 1));
        assertThat(jar.csrf()).as("token after pause").isEqualTo(bootstrap);
    }

    // red when: as CT-1, for the pupil: the cookie is cleared after the join and the second heartbeat answers 403
    @Test
    void CT2_pupilInOneJar_joinSnapshotThreeHeartbeats_allPassWithTheBootstrapToken() throws Exception {
        Created session = newSession();

        joinAndWork(new Jar(), session.code());
    }

    // red when: CSRF is switched off or ignored for the admin routes (a missing or a different header is accepted), or a
    // refusal spoils the cookie so that the next request with the right header fails
    @Test
    void CT3_csrfStillEnforced_missingAndWrongHeaderRefused_nextWithRightHeaderPasses() throws Exception {
        Jar jar = new Jar();
        String bootstrap = jar.bootstrap();
        login(jar);
        UUID sessionId = createSession(jar);
        expectOk("start", command(jar, sessionId, "start", 0));
        String body = commandBody(UUID.randomUUID(), 1);
        String path = SESSIONS + "/" + sessionId + "/pause";

        expectCsrfRefusal("no header", jar.sendWith("POST", path, body, null));
        assertThat(jar.csrf()).as("token after the refusal without header").isEqualTo(bootstrap);
        expectCsrfRefusal("wrong header", jar.sendWith("POST", path, body, bootstrap + "x"));
        assertThat(jar.csrf()).as("token after the refusal with a wrong header").isEqualTo(bootstrap);
        expectOk("right header", jar.send("POST", path, body));
    }

    // red when: /screen/*/access is exempt from CSRF, or /admin/** is permitted without a cookie, or the public GET routes
    // (by-code lookup, csrf) need a login
    @Test
    void CT4_screenAccessAndPublicRoutes_keepTheirRules() throws Exception {
        Created session = newSession();
        Jar jar = new Jar();
        jar.bootstrap();
        String access = "/api/v1/screen/" + session.id() + "/access";
        String body = "{\"token\":\"" + session.screenToken() + "\"}";

        expectCsrfRefusal("screen access without header", jar.sendWith("POST", access, body, null));
        expectOk("screen access with the header", jar.send("POST", access, body));
        assertThat(jar.cookie("nr_screen")).as("the screen cookie is in the jar").isNotBlank();

        Jar anonymous = new Jar();
        HttpResponse<String> lookup = anonymous.send("GET", "/api/v1/sessions/by-code/" + session.code(), null);
        assertThat(lookup.statusCode()).as(lookup.body()).isEqualTo(200);
        anonymous.bootstrap();
        HttpResponse<String> create = anonymous.send("POST", SESSIONS, createBody(UUID.randomUUID(), "robotics", "1.1.0"));
        assertThat(create.statusCode()).as("create without a cookie: " + create.body()).isEqualTo(401);
    }

    // red when: any answer of login, me, create, start, join, snapshot, heartbeat, logout sets or clears XSRF-TOKEN (the
    // revert of the fix shows Set-Cookie: XSRF-TOKEN=; Max-Age=0 on GET /admin/me), or GET /csrf returns a new value,
    // or the token of the bootstrap is refused at the login after the logout
    @Test
    void CT5_noAnswerTouchesTheXsrfCookie_tokenKeptAtLoginAndLogout() throws Exception {
        Created pupilSession = newSession();
        Jar teacher = new Jar();
        String bootstrap = teacher.bootstrap();

        login(teacher);
        expectOk("me", teacher.send("GET", ME, null));
        UUID sessionId = createSession(teacher);
        expectOk("start", command(teacher, sessionId, "start", 0));
        HttpResponse<String> csrf = teacher.send("GET", CSRF, null);
        assertThat(csrf.statusCode()).isEqualTo(200);
        assertThat(json(csrf.body()).get("token").text()).as("GET /csrf with the admin cookie").isEqualTo(bootstrap);
        assertThat(teacher.xsrfSetCookies).as("Set-Cookie XSRF-TOKEN on the teacher's answers").isEmpty();

        Jar pupil = new Jar();
        joinAndWork(pupil, pupilSession.code());
        assertThat(pupil.xsrfSetCookies).as("Set-Cookie XSRF-TOKEN on the pupil's answers").isEmpty();

        HttpResponse<String> logout = teacher.send("POST", LOGOUT, null);
        assertThat(logout.statusCode()).as(logout.body()).isEqualTo(204);
        assertThat(teacher.csrf()).as("token after logout").isEqualTo(bootstrap);
        login(teacher);
        assertThat(teacher.csrf()).as("token after the second login").isEqualTo(bootstrap);
        assertThat(teacher.xsrfSetCookies).as("Set-Cookie XSRF-TOKEN on logout and login").isEmpty();
    }
}
