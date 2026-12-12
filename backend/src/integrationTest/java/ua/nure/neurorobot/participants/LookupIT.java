package ua.nure.neurorobot.participants;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.support.SessionFixture;

/** Row I17: the public lookup of a session by code. */
class LookupIT extends AbstractParticipantsIT {

    @SuppressWarnings("unchecked")
    @Test
    @DisplayName("I17 the lookup of a fixture code answers 200 with joinable, the count of this session only, the avatar options and the world title; an unknown code is 404")
    void i17_lookup() throws Exception {
        // red when the count covers the participants of all sessions
        SessionFixture session = newSession();
        SessionFixture other = newSession();
        join(session, "Robo");
        join(other, "Anna");
        join(other, "Boris");

        HttpResponse<String> response = send("GET", "/api/v1/sessions/by-code/" + session.sessionCode(), null, null, false);

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        Map<String, Object> body = map(response.body());
        assertThat(body.get("code")).isEqualTo(session.sessionCode());
        assertThat(body.get("status")).isEqualTo("LOBBY");
        assertThat(body.get("joinable")).isEqualTo(true);
        assertThat(body.get("participantCount")).isEqualTo(1);
        assertThat(body.get("maxParticipants")).isEqualTo(40);
        assertThat(body.get("worldTitle")).isEqualTo(ParticipantsItData.WORLD_TITLE);
        Map<String, Object> options = (Map<String, Object>) body.get("avatarOptions");
        assertThat((List<String>) options.get("bodyColors")).contains("SKY", "TEAL");
        assertThat((List<String>) options.get("eyeStyles")).contains("ROUND");
        assertThat((List<String>) options.get("details")).contains("NONE");

        HttpResponse<String> second = send("GET", "/api/v1/sessions/by-code/" + other.sessionCode(), null, null, false);
        assertThat(map(second.body()).get("participantCount")).isEqualTo(2);

        HttpResponse<String> unknown = send("GET", "/api/v1/sessions/by-code/ZZZZZZ", null, null, false);
        assertThat(unknown.statusCode()).as(unknown.body()).isEqualTo(404);
        assertThat(problemCode(unknown)).isEqualTo("SESSION_NOT_FOUND");
    }
}
