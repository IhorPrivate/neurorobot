package ua.nure.neurorobot.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import ua.nure.neurorobot.auth.config.AuthProperties;
import ua.nure.neurorobot.support.AbstractIT;

@ExtendWith(OutputCaptureExtension.class)
class AdminAuthFlowIT extends AbstractIT {

    private static final String LOGIN = "/api/v1/admin/login";
    private static final String LOGOUT = "/api/v1/admin/logout";
    private static final String ME = "/api/v1/admin/me";

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AuthProperties auth;

    @AfterEach
    void deleteTokens() {
        jdbc.update("DELETE FROM admin_auth_sessions WHERE admin_id IN (SELECT id FROM admin_accounts WHERE username = ?)",
                auth.admin().username());
    }

    private HttpResponse<String> login(String forwardedFor, String csrf, String username, String password) throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(LOGIN))
                .header("Content-Type", "application/json")
                .header("X-Forwarded-For", forwardedFor)
                .POST(HttpRequest.BodyPublishers.ofString("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"));
        if (csrf != null) {
            request.header("Cookie", "XSRF-TOKEN=" + csrf).header("X-XSRF-TOKEN", csrf);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> loginAsAdmin(String forwardedFor, String csrf) throws IOException, InterruptedException {
        return login(forwardedFor, csrf, auth.admin().username(), auth.admin().password());
    }

    /** Logs in with the configured credentials and returns the raw value of the cookie nr_admin. */
    private String loginForToken(String forwardedFor, String csrf) throws IOException, InterruptedException {
        HttpResponse<String> response = loginAsAdmin(forwardedFor, csrf);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return cookieValue(adminCookie(response));
    }

    /** Sends a request without body; the cookie XSRF-TOKEN and the header X-XSRF-TOKEN only when {@code csrf} is set. */
    private HttpResponse<String> call(String method, String path, String csrf, String rawToken) throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path));
        List<String> cookies = new ArrayList<>();
        if (csrf != null) {
            cookies.add("XSRF-TOKEN=" + csrf);
            request.header("X-XSRF-TOKEN", csrf);
        }
        if (rawToken != null) {
            cookies.add("nr_admin=" + rawToken);
        }
        if (!cookies.isEmpty()) {
            request.header("Cookie", String.join("; ", cookies));
        }
        request.method(method, HttpRequest.BodyPublishers.noBody());
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String adminCookie(HttpResponse<String> response) {
        return response.headers().allValues("Set-Cookie").stream().filter(c -> c.startsWith("nr_admin=")).findFirst().orElse(null);
    }

    private static String cookieValue(String setCookie) {
        assertThat(setCookie).as("Set-Cookie nr_admin").isNotNull();
        return setCookie.substring("nr_admin=".length(), setCookie.indexOf(';'));
    }

    private static String jsonString(String json, String name) {
        Matcher matcher = Pattern.compile("\"" + name + "\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
        assertThat(matcher.find()).as(name + " in " + json).isTrue();
        return matcher.group(1);
    }

    private static String sha256(String raw) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));
    }

    // red when: the token row holds the raw token, the cookie lacks an attribute, a JSESSIONID is set, or the body misses a field
    @Test
    void I02_login_validCredentials_setsAdminCookieAndStoresOnlyTheHash() throws Exception {
        HttpResponse<String> response = loginAsAdmin("10.1.2.1", fetchCsrfToken());

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(UUID.fromString(jsonString(response.body(), "adminId"))).isNotNull();
        assertThat(jsonString(response.body(), "username")).isEqualTo(auth.admin().username());
        assertThat(Instant.parse(jsonString(response.body(), "sessionExpiresAt"))).isAfter(Instant.now());
        String setCookie = adminCookie(response);
        String raw = cookieValue(setCookie);
        assertThat(raw).isNotBlank();
        assertThat(setCookie).contains("HttpOnly", "SameSite=Strict", "Path=/", "Secure");
        assertThat(String.join("; ", response.headers().allValues("Set-Cookie"))).doesNotContain("JSESSIONID");
        Integer rows = jdbc.queryForObject("SELECT count(*) FROM admin_auth_sessions WHERE token_hash = ?", Integer.class, sha256(raw));
        assertThat(rows).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM admin_auth_sessions WHERE token_hash = ?", Integer.class, raw)).isZero();
        assertThat(setCookie).contains("Max-Age=43200");
    }

    // red when: the authenticator is not wired into the filter chain, so the cookie never identifies the admin
    @Test
    void I03_me_withTheLoginCookie_returnsTheSameAdmin() throws Exception {
        String csrf = fetchCsrfToken();
        HttpResponse<String> login = loginAsAdmin("10.1.3.1", csrf);
        String raw = cookieValue(adminCookie(login));

        HttpResponse<String> me = call("GET", ME, null, raw);

        assertThat(me.statusCode()).as(me.body()).isEqualTo(200);
        assertThat(jsonString(me.body(), "adminId")).isEqualTo(jsonString(login.body(), "adminId"));
        assertThat(jsonString(me.body(), "username")).isEqualTo(jsonString(login.body(), "username"));
        // the database keeps microseconds, the login answer holds the in-memory instant
        Instant loginExpiry = Instant.parse(jsonString(login.body(), "sessionExpiresAt"));
        Instant meExpiry = Instant.parse(jsonString(me.body(), "sessionExpiresAt"));
        assertThat(Duration.between(loginExpiry, meExpiry).abs()).isLessThan(Duration.ofMillis(1));
    }

    // red when: the revoked token is still accepted by the authenticator, or logout answers another status or does not
    // clear the cookie; the second logout has no session lookup of its own, so only the authenticator can refuse it
    @Test
    void I04_logout_revokesTheTokenAndClearsTheCookie() throws Exception {
        String csrf = fetchCsrfToken();
        String raw = loginForToken("10.1.4.1", csrf);

        HttpResponse<String> logout = call("POST", LOGOUT, csrf, raw);
        HttpResponse<String> me = call("GET", ME, null, raw);
        HttpResponse<String> secondLogout = call("POST", LOGOUT, csrf, raw);

        assertThat(logout.statusCode()).isEqualTo(204);
        String cleared = adminCookie(logout);
        assertThat(cleared).startsWith("nr_admin=;").contains("Max-Age=0");
        assertThat(me.statusCode()).isEqualTo(401);
        assertThat(me.body()).contains("\"code\":\"UNAUTHENTICATED\"");
        assertThat(secondLogout.statusCode()).as(secondLogout.body()).isEqualTo(401);
        assertThat(secondLogout.body()).contains("\"code\":\"UNAUTHENTICATED\"");
    }

    // red when: the unknown user gets another status, detail or cookie than the wrong password
    @Test
    void I05_login_wrongPasswordAndUnknownUser_answerIdentically() throws Exception {
        String csrf = fetchCsrfToken();

        HttpResponse<String> wrong = login("10.1.5.1", csrf, auth.admin().username(), "not-the-password");
        HttpResponse<String> unknown = login("10.1.5.2", csrf, "nobody-here", "not-the-password");

        for (HttpResponse<String> response : List.of(wrong, unknown)) {
            assertThat(response.statusCode()).isEqualTo(401);
            assertThat(response.body()).contains("\"code\":\"INVALID_CREDENTIALS\"");
            assertThat(adminCookie(response)).isNull();
        }
        assertThat(jsonString(unknown.body(), "detail")).isEqualTo(jsonString(wrong.body(), "detail"));
    }

    // red when: the login limit does not reach the real route, or the limit is shared between addresses
    @Test
    void I06_login_sixthAttemptFromOneAddress_isRateLimited() throws Exception {
        String csrf = fetchCsrfToken();
        for (int i = 0; i < 5; i++) {
            assertThat(login("10.1.6.1", csrf, auth.admin().username(), "not-the-password").statusCode()).as("attempt " + (i + 1)).isEqualTo(401);
        }

        HttpResponse<String> limited = loginAsAdmin("10.1.6.1", csrf);
        HttpResponse<String> otherAddress = loginAsAdmin("10.1.6.2", csrf);

        assertThat(limited.statusCode()).isEqualTo(429);
        assertThat(limited.body()).contains("\"code\":\"RATE_LIMITED\"");
        assertThat(Integer.parseInt(limited.headers().firstValue("Retry-After").orElse("0"))).isGreaterThanOrEqualTo(1);
        assertThat(adminCookie(limited)).isNull();
        assertThat(otherAddress.statusCode()).isEqualTo(200);
    }

    // red when: the limiter picks its bucket by the raw request URI, so an encoded spelling of the login route reaches
    // adminLogin without touching the login bucket (review R1-X1)
    @Test
    void I12_login_encodedPathSpelling_countsAgainstTheLoginLimit() throws Exception {
        String csrf = fetchCsrfToken();
        String encodedLogin = "/api/v1/admin/logi%6E";
        for (int i = 0; i < 5; i++) {
            HttpResponse<String> attempt = http.send(HttpRequest.newBuilder(uri(encodedLogin))
                    .header("Content-Type", "application/json")
                    .header("X-Forwarded-For", "10.1.12.1")
                    .header("Cookie", "XSRF-TOKEN=" + csrf).header("X-XSRF-TOKEN", csrf)
                    .POST(HttpRequest.BodyPublishers.ofString("{\"username\":\"" + auth.admin().username() + "\",\"password\":\"not-the-password\"}"))
                    .build(), HttpResponse.BodyHandlers.ofString());
            // the encoded path reaches the login handler: the guess is checked
            assertThat(attempt.statusCode()).as("attempt " + (i + 1) + ": " + attempt.body()).isEqualTo(401);
            assertThat(attempt.body()).contains("\"code\":\"INVALID_CREDENTIALS\"");
        }

        HttpResponse<String> limited = login("10.1.12.1", csrf, auth.admin().username(), "not-the-password");

        assertThat(limited.statusCode()).as(limited.body()).isEqualTo(429);
        assertThat(limited.body()).contains("\"code\":\"RATE_LIMITED\"");
    }

    // red when: login or logout is exempt from the CSRF check, or the answer is not CSRF_INVALID
    @Test
    void I09_authMutations_withoutCsrfHeader_answer403CsrfInvalid() throws Exception {
        HttpResponse<String> loginWithoutCsrf = loginAsAdmin("10.1.9.1", null);
        String raw = loginForToken("10.1.9.2", fetchCsrfToken());

        HttpResponse<String> logoutWithoutCsrf = call("POST", LOGOUT, null, raw);
        HttpResponse<String> me = call("GET", ME, null, raw);

        assertThat(loginWithoutCsrf.statusCode()).isEqualTo(403);
        assertThat(loginWithoutCsrf.body()).contains("\"code\":\"CSRF_INVALID\"");
        assertThat(logoutWithoutCsrf.statusCode()).isEqualTo(403);
        assertThat(logoutWithoutCsrf.body()).contains("\"code\":\"CSRF_INVALID\"");
        assertThat(me.statusCode()).isEqualTo(200);
    }

    // red when: @Valid is missing on the login body, or a violated field is not reported in errors
    @Test
    void I10_login_withTooShortFields_answers400WithBothFields() throws Exception {
        HttpResponse<String> response = login("10.1.10.1", fetchCsrfToken(), "ab", "1234567");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.headers().firstValue("Content-Type").orElse("")).startsWith("application/problem+json");
        assertThat(response.body()).contains("\"code\":\"VALIDATION_FAILED\"", "\"field\":\"username\"", "\"field\":\"password\"");
    }

    // red when: the password, the cookie value or its hash is written to the log during login, me or logout
    @Test
    void I11_loginMeLogout_neverLogTheSecrets(CapturedOutput output) throws Exception {
        String csrf = fetchCsrfToken();
        String raw = loginForToken("10.1.11.1", csrf);
        call("GET", ME, null, raw);
        call("POST", LOGOUT, csrf, raw);

        assertThat(output.getAll())
                .doesNotContain(auth.admin().password())
                .doesNotContain(raw)
                .doesNotContain(sha256(raw));
    }
}
