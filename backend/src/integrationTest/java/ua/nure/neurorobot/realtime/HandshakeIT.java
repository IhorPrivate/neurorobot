package ua.nure.neurorobot.realtime;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.auth.service.AdminPrincipal;
import ua.nure.neurorobot.auth.service.ParticipantPrincipal;
import java.util.UUID;

/** Rows I01, I02, I04, I05, I06 and I23: the WebSocket handshake and the CONNECT frame (events.md section 1). */
class HandshakeIT extends AbstractRealtimeIT {

    // I01: goes red when the socket user is not the NrAuthenticationToken (the decorator or interceptor refuses CONNECT).
    @Test
    void I01_player_withAValidCookieAndThePublicOrigin_isConnected() throws Exception {
        ParticipantPrincipal player = newParticipant();

        StompTestClient client = connect(player);

        assertThat(client.connectedHeaders()).isNotNull();
        assertThat(client.isConnected()).isTrue();
    }

    // I02: goes red when /ws is permitAll, or ?role= defaults to player.
    @Test
    void I02_noCookie_orNoRoleParameter_answers401() throws Exception {
        ParticipantPrincipal player = newParticipant();
        String token = tokens.issue(player);

        assertThat(handshakeStatus("?role=player", null, origin())).isEqualTo(401);
        assertThat(handshakeStatus("", "nr_player=" + token, origin())).isEqualTo(401);
        assertThat(handshakeStatus("?role=player", "nr_player=" + token, origin())).isEqualTo(101);
    }

    // I04: goes red when every origin is allowed.
    @Test
    void I04_validCookie_withAForeignOrigin_answers403() throws Exception {
        String token = tokens.issue(newParticipant());

        assertThat(handshakeStatus("?role=player", "nr_player=" + token, "http://evil.example")).isEqualTo(403);
    }

    // I05: goes red when every role is tried for /ws, or a revoked token is still accepted.
    @Test
    void I05_cookieOfAnotherRole_andARevokedToken_answer401() throws Exception {
        String adminToken = tokens.issue(new AdminPrincipal(UUID.randomUUID(), "teacher"));
        String revoked = tokens.issue(newParticipant());
        tokens.revoke(revoked);

        assertThat(handshakeStatus("?role=player", "nr_admin=" + adminToken, origin())).isEqualTo(401);
        assertThat(handshakeStatus("?role=player", "nr_player=" + adminToken, origin())).isEqualTo(401);
        assertThat(handshakeStatus("?role=player", "nr_player=" + revoked, origin())).isEqualTo(401);
    }

    // I06: goes red when the broker heart-beat is 0,0.
    @Test
    void I06_connectedFrame_announcesTheTenSecondHeartbeat() throws Exception {
        StompTestClient client = connect(newParticipant());

        assertThat(client.connectedHeaders().getFirst("heart-beat")).isEqualTo("10000,10000");
    }

    // I23: goes red when a 70 KB frame passes (setMessageSizeLimit removed and no container limit either).
    @Test
    void I23_aFrameAbove64KiB_closesTheSocket() throws Exception {
        ParticipantPrincipal player = newParticipant();
        StompTestClient client = connect(player);

        String topic = "/topic/session." + player.sessionId();
        client.subscribePadded(topic, 70_000);

        assertThat(client.awaitClosed(WAIT, TimeUnit.SECONDS)).isTrue();
        // the frame was rejected by the size limit, not accepted and closed for another reason
        assertThat(subscriptions.await(player.getName(), topic, 1, TimeUnit.SECONDS)).as("subscription accepted").isFalse();
    }

    // I28: goes red when the container keeps its 8 KB text buffer (the 20 KB frame closes the socket).
    @Test
    void I28_aFrameBetween8KBAnd64KiB_isAccepted() throws Exception {
        ParticipantPrincipal player = newParticipant();
        StompTestClient client = connect(player);
        String topic = "/topic/session." + player.sessionId();

        client.subscribePadded(topic, 20_000);

        assertThat(subscriptions.await(player.getName(), topic, WAIT, TimeUnit.SECONDS)).as("20 KB frame accepted").isTrue();
        assertThat(client.awaitClosed(1, TimeUnit.SECONDS)).as("socket stays open").isFalse();
    }
}
