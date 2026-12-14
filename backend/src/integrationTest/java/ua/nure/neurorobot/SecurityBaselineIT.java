package ua.nure.neurorobot;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.support.AbstractIT;

/**
 * What the skeleton guarantees over real HTTP before any feature exists: protected routes answer 401, public
 * routes are open and reach their services (an unknown session code answers 404), mutations need the double-submit CSRF token, and every error is
 * {@code application/problem+json}.
 */
class SecurityBaselineIT extends AbstractIT {

    private static final String JOIN = """
            {"commandId":"5f0c2f0e-8a35-4c0f-9d0b-0a7a3e3f9a11","sessionCode":"K7QM2X","alias":"Robo","robotName":"Bolt",
             "avatar":{"bodyColor":"SKY","eyeStyle":"ROUND","detail":"NONE"}}
            """;

    @Test
    void protectedRoutes_answer401ProblemJson() throws Exception {
        String sessionId = UUID.randomUUID().toString();
        for (String path : new String[] {
            "/api/v1/admin/me", "/api/v1/admin/worlds", "/api/v1/player/me/snapshot", "/api/v1/player/model",
            "/api/v1/screen/" + sessionId + "/leaderboard", "/api/v1/admin/sessions/" + sessionId + "/dashboard", "/ws?role=player"}) {
            HttpResponse<String> response = get(path);

            assertThat(response.statusCode()).as(path).isEqualTo(401);
            assertThat(response.headers().firstValue("Content-Type").orElse("")).as(path).startsWith("application/problem+json");
            assertThat(response.body()).as(path).contains("\"code\":\"UNAUTHENTICATED\"");
        }
    }

    @Test
    void csrfBootstrap_returnsTheTokenAndSetsTheCookie() throws Exception {
        HttpResponse<String> response = get("/api/v1/csrf");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"headerName\":\"X-XSRF-TOKEN\"", "\"cookieName\":\"XSRF-TOKEN\"");
        String cookie = String.join("; ", response.headers().allValues("Set-Cookie"));
        assertThat(cookie).contains("XSRF-TOKEN=", "Path=/", "SameSite=Strict", "Secure");
        assertThat(cookie).doesNotContain("HttpOnly");
        assertThat(cookie).doesNotContain("JSESSIONID");
    }

    @Test
    void mutationWithoutCsrfToken_answers403CsrfInvalid() throws Exception {
        HttpResponse<String> response = postJson("/api/v1/join", JOIN, null);

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(response.headers().firstValue("Content-Type").orElse("")).startsWith("application/problem+json");
        assertThat(response.body()).contains("\"code\":\"CSRF_INVALID\"");
    }

    @Test
    // I17: red when the join of an unknown code does not reach the real participant service (501 again) or answers 500
    void publicJoin_withAnUnknownCode_answers404SessionNotFound() throws Exception {
        HttpResponse<String> response = postJson("/api/v1/join", JOIN, fetchCsrfToken());

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.headers().firstValue("Content-Type").orElse("")).startsWith("application/problem+json");
        assertThat(response.body()).contains("\"status\":404", "\"code\":\"SESSION_NOT_FOUND\"");
    }

    @Test
    // I17: red when the lookup of an unknown code does not reach the real participant service (501 again) or answers 500
    void publicLookup_withAnUnknownCode_answers404SessionNotFound() throws Exception {
        HttpResponse<String> response = get("/api/v1/sessions/by-code/K7QM2X");

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).contains("\"code\":\"SESSION_NOT_FOUND\"");
    }

    @Test
    void publicLookup_withAMalformedCode_answers400() throws Exception {
        HttpResponse<String> response = get("/api/v1/sessions/by-code/bad");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("\"code\":\"VALIDATION_FAILED\"");
    }

    @Test
    void oversizedBody_answers413() throws Exception {
        String big = "{\"x\":\"" + "a".repeat(70_000) + "\"}";

        HttpResponse<String> response = postJson("/api/v1/join", big, fetchCsrfToken());

        assertThat(response.statusCode()).isEqualTo(413);
        assertThat(response.body()).contains("\"code\":\"MALFORMED_REQUEST\"");
    }
}
