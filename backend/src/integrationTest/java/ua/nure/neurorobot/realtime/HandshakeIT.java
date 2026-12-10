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

    // I23: goes red when the 64 KiB limit is not the limit: a 20 KB frame closes the socket (container default of 8 KB)
    // or a 70 KB frame passes (setMessageSizeLimit removed).
    @Test
    void I23_aFrameAbove64KiB_closesTheSocket_aSmallerOneDoesNot() throws Exception {
        ParticipantPrincipal small = newParticipant();
        StompTestClient smallClient = connect(small);
        String topic = "/topic/session." + small.sessionId();
        smallClient.subscribePadded(topic, 20_000);
        assertThat(subscriptions.await(small.getName(), topic, WAIT, TimeUnit.SECONDS)).as("20 KB frame accepted").isTrue();
        assertThat(smallClient.awaitClosed(1, TimeUnit.SECONDS)).as("20 KB frame keeps the socket open").isFalse();

        ParticipantPrincipal big = newParticipant();
        StompTestClient bigClient = connect(big);
        bigClient.subscribePadded("/topic/session." + big.sessionId(), 70_000);

        assertThat(bigClient.awaitClosed(WAIT, TimeUnit.SECONDS)).isTrue();
    }
}
