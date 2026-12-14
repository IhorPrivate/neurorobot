package ua.nure.neurorobot.participants;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.service.DenialReason;
import ua.nure.neurorobot.sessions.service.GuardResult;
import ua.nure.neurorobot.support.SessionFixture;

/** Row I13: the player snapshot is assembled over HTTP from the real participant rows and the mocked ports. */
class PlayerSnapshotIT extends AbstractParticipantsIT {

    @SuppressWarnings("unchecked")
    private static Map<String, Object> child(Map<String, Object> parent, String key) {
        return (Map<String, Object>) parent.get(key);
    }

    @Test
    @DisplayName("I13 the snapshot answers 200 with the own ids, the participant state version, two stages, the guards as permissions, no owned upgrades and no active attempt")
    void i13_snapshotOverHttp() throws Exception {
        // red when the version is read from the session (7) instead of the participant state (0)
        SessionFixture session = newSession();
        Joined joined = join(session, "Robo");
        stubSession(session, SessionStatus.LOBBY, 0, false, 7L);
        when(stateMachine.canBuy(any(), any())).thenReturn(GuardResult.deny(DenialReason.SESSION_PAUSED));

        HttpResponse<String> response = send("GET", "/api/v1/player/me/snapshot", null, joined.token(), false);

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        Map<String, Object> body = map(response.body());
        assertThat(body.get("participantId")).isEqualTo(joined.participantId().toString());
        assertThat(body.get("sessionId")).isEqualTo(session.sessionId().toString());
        assertThat(body.get("version")).isEqualTo(0);
        assertThat(child(body, "session").get("version")).isEqualTo(7);
        assertThat(body.get("stage")).isEqualTo(0);
        assertThat(body.get("attemptsUsed")).isEqualTo(0);
        assertThat((List<?>) body.get("stages")).hasSize(2);
        assertThat(body.get("walletBalance")).isEqualTo(100);
        assertThat((List<?>) body.get("ownedUpgradeKeys")).isEmpty();
        assertThat(body.get("activeAttempt")).isNull();
        assertThat(child(body, "participant").get("alias")).isEqualTo("Robo");
        Map<String, Object> permissions = child(body, "permissions");
        assertThat(child(permissions, "canBuy").get("allowed")).isEqualTo(false);
        assertThat(child(permissions, "canBuy").get("reason")).isEqualTo("SESSION_PAUSED");
        assertThat(child(permissions, "canTrain").get("allowed")).isEqualTo(true);
        assertThat(child(permissions, "canEditWeights").get("allowed")).isEqualTo(true);
        assertThat(body.get("serverTime")).isNotNull();
    }
}
