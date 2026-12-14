package ua.nure.neurorobot.sessions;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Rows I11 and I12: the screen cookie, its binding to one session, and the rotation of the screen token. */
class ScreenAccessIT extends SessionItSupport {

    private static String accessPath(UUID sessionId) {
        return "/api/v1/screen/" + sessionId + "/access";
    }

    private static String viewPath(UUID sessionId) {
        return "/api/v1/screen/" + sessionId + "/session";
    }

    private HttpResponse<String> access(UUID sessionId, String token) throws Exception {
        return postJson(accessPath(sessionId), "{\"token\":\"" + token + "\"}", csrf);
    }

    // red when: requireViewer lets any screen read any session (the cookie of another session passes), the cookie lacks
    // HttpOnly or SameSite=Strict, a wrong token is not SCREEN_TOKEN_INVALID, or another teacher may read the screen view
    @Test
    void I11_screenAccess_cookieReadsItsOwnSessionOnly_ownerAdminReads_otherAdminIsForbidden() throws Exception {
        Created session = newSession();
        Admin other = newAdmin();
        Created foreign = newSession(other);

        HttpResponse<String> granted = access(session.id(), session.screenToken());

        assertThat(granted.statusCode()).as(granted.body()).isEqualTo(200);
        assertThat(json(granted.body()).get("sessionId").text()).isEqualTo(session.id().toString());
        assertThat(json(granted.body()).get("expiresAt").isNull()).isFalse();
        String cookie = granted.headers().allValues("Set-Cookie").stream().filter(c -> c.startsWith("nr_screen=")).findFirst().orElse(null);
        assertThat(cookie).isNotNull().startsWith("nr_screen=" + session.screenToken() + ";").contains("HttpOnly", "SameSite=Strict");

        Json view = ok(screenGet(viewPath(session.id()), session.screenToken()));
        assertThat(view.get("participantCount").number()).isZero();
        assertThat(view.get("worldTitle").text()).isEqualTo("Robotics");
        assertThat(view.get("session").get("id").text()).isEqualTo(session.id().toString());
        assertThat(view.get("session").get("status").text()).isEqualTo("LOBBY");
        assertThat(view.get("joinUrl").text()).endsWith("/player/join?code=" + session.code());

        problem(access(session.id(), "A".repeat(43)), 401, "SCREEN_TOKEN_INVALID");
        problem(access(session.id(), foreign.screenToken()), 401, "SCREEN_TOKEN_INVALID");

        problem(screenGet(viewPath(foreign.id()), session.screenToken()), 403, "FORBIDDEN");
        assertThat(ok(adminGet(viewPath(session.id()))).get("session").get("id").text()).isEqualTo(session.id().toString());
        problem(adminGet(other, viewPath(session.id())), 403, "FORBIDDEN");
    }

    // red when: the old hash is kept (the old cookie still reads), the new token does not work, a finished session can be
    // rotated, or a cancelled session stops being readable by its screen
    @Test
    void I12_rotateScreenToken_oldTokenStopsNewWorks_finishedIsRefused_cancelledStaysReadable() throws Exception {
        Created session = newSession();
        assertThat(screenGet(viewPath(session.id()), session.screenToken()).statusCode()).isEqualTo(200);

        Json rotated = ok(adminPost(SESSIONS + "/" + session.id() + "/screen-token", ""));

        String fresh = rotated.get("screenToken").text();
        assertThat(rotated.get("sessionId").text()).isEqualTo(session.id().toString());
        assertThat(fresh).isNotEqualTo(session.screenToken());
        assertThat(rotated.get("screenUrl").text()).endsWith("/screen/" + session.id() + "#token=" + fresh);
        problem(screenGet(viewPath(session.id()), session.screenToken()), 401, "UNAUTHENTICATED");
        problem(access(session.id(), session.screenToken()), 401, "SCREEN_TOKEN_INVALID");
        assertThat(screenGet(viewPath(session.id()), fresh).statusCode()).isEqualTo(200);
        assertThat(access(session.id(), fresh).statusCode()).isEqualTo(200);
        assertThat(versionInDb(session.id())).as("the rotation is no state change").isZero();
        assertThat(controlTypes(session.id())).containsExactly("CREATE", "SCREEN_TOKEN");

        run(session.id(), "start", 0);
        run(session.id(), "finish", 1);
        problem(adminPost(SESSIONS + "/" + session.id() + "/screen-token", ""), 409, "SESSION_FINISHED");

        Created cancelled = newSession();
        ok(command(admin, cancelled.id(), "cancel", 0));
        Json view = ok(screenGet(viewPath(cancelled.id()), cancelled.screenToken()));
        assertThat(view.get("session").get("status").text()).isEqualTo("CANCELLED");
    }
}
