package ua.nure.neurorobot.participants;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.support.SessionFixture;

/** Row I14: the player routes need a valid player cookie, and the mutations need the CSRF token. */
class PlayerAccessIT extends AbstractParticipantsIT {

    private void assertUnauthenticated(String token) throws Exception {
        HttpResponse<String> ready = post("/api/v1/player/ready", readyBody(UUID.randomUUID(), 0, true), token);
        HttpResponse<String> beat = post("/api/v1/player/heartbeat", null, token);
        HttpResponse<String> complete = post("/api/v1/player/stage/complete", completeBody(UUID.randomUUID(), 0, 1), token);
        HttpResponse<String> snapshot = send("GET", "/api/v1/player/me/snapshot", null, token, false);

        for (HttpResponse<String> answer : List.of(ready, beat, complete, snapshot)) {
            assertThat(answer.statusCode()).as(answer.uri() + " " + answer.body()).isEqualTo(401);
            assertThat(problemCode(answer)).isEqualTo("UNAUTHENTICATED");
        }
    }

    @Test
    @DisplayName("I14 without a cookie or with a revoked cookie ready, heartbeat, complete and the snapshot answer 401; ready without the CSRF header answers 403 CSRF_INVALID")
    void i14_playerRoutesNeedACookieAndCsrf() throws Exception {
        // red when /player/** is open to everyone (permitAll): the anonymous calls get past authentication
        SessionFixture session = newSession();
        Joined joined = join(session, "Robo");

        assertUnauthenticated(null);

        HttpResponse<String> noCsrf = send("POST", "/api/v1/player/ready", readyBody(UUID.randomUUID(), 0, true), joined.token(), false);

        assertThat(noCsrf.statusCode()).as(noCsrf.body()).isEqualTo(403);
        assertThat(problemCode(noCsrf)).isEqualTo("CSRF_INVALID");
        assertThat(stateVersion(joined.participantId())).isEqualTo(0L);

        authService.revokeSession(session.sessionId());

        assertUnauthenticated(joined.token());
        assertThat(stateVersion(joined.participantId())).isEqualTo(0L);
    }
}
