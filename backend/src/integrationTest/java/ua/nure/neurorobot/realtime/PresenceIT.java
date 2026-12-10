package ua.nure.neurorobot.realtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.EnumSet;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.auth.service.AdminPrincipal;
import ua.nure.neurorobot.auth.service.AdminSessionsRevoked;
import ua.nure.neurorobot.auth.service.ParticipantPrincipal;
import ua.nure.neurorobot.events.api.ParticipantConnectionChanged;
import ua.nure.neurorobot.events.api.ParticipantRecovered;
import ua.nure.neurorobot.realtime.StompTestClient.Frame;
import ua.nure.neurorobot.realtime.service.Audience;

/** Rows I03, I20, I21, I22 and I25: presence signals and the closing of sockets on token loss. */
class PresenceIT extends AbstractRealtimeIT {

    private ParticipantConnectionChanged nextPresence(ParticipantPrincipal player) throws InterruptedException {
        ParticipantConnectionChanged event = presence.queue(player.participantId()).poll(WAIT, TimeUnit.SECONDS);
        assertThat(event).as("a presence change within " + WAIT + " s").isNotNull();
        return event;
    }

    private void assertNoPresence(ParticipantPrincipal player) throws InterruptedException {
        assertThat(presence.queue(player.participantId()).poll(1, TimeUnit.SECONDS)).as("no presence change").isNull();
    }

    // I03: goes red when the listener is @EventListener (the rolled-back one closes) or every admin is closed.
    @Test
    void I03_adminSessionsRevoked_closesOnlyTheSocketOfThatAdminAfterCommit() throws Exception {
        UUID sessionId = UUID.randomUUID();
        AdminPrincipal first = new AdminPrincipal(UUID.randomUUID(), "first");
        AdminPrincipal second = new AdminPrincipal(UUID.randomUUID(), "second");
        when(access.isAdminOfSession(first.adminId(), sessionId)).thenReturn(true);
        when(access.isAdminOfSession(second.adminId(), sessionId)).thenReturn(true);
        StompTestClient firstClient = connect(first);
        StompTestClient secondClient = connect(second);
        subscribe(firstClient, first, "/topic/admin." + sessionId);
        BlockingQueue<Frame> secondFrames = subscribe(secondClient, second, "/topic/admin." + sessionId);

        assertThatThrownBy(() -> probe.publishEventAndFail(new AdminSessionsRevoked(first.adminId())))
                .isInstanceOf(IllegalStateException.class);
        assertThat(firstClient.awaitClosed(1, TimeUnit.SECONDS)).as("rolled back: nothing closes").isFalse();

        probe.publishEvent(new AdminSessionsRevoked(first.adminId()));

        assertThat(firstClient.awaitClosed(WAIT, TimeUnit.SECONDS)).as("committed: the admin's socket closes").isTrue();
        String type = uniqueType();
        publisher.publishAfterCommit(message(sessionId, EnumSet.of(Audience.ADMIN), null, type, new ProbeData("a", 1)));
        assertThat(next(secondFrames).headers().getFirst("event-type")).isEqualTo(type);
        assertThat(secondClient.isConnected()).isTrue();
    }

    // I20: goes red when presence is published outside a transaction (no after-commit listener fires) or on every socket.
    @Test
    void I20_presence_isSignalledForTheFirstSocketAndTheLastClose() throws Exception {
        ParticipantPrincipal player = newParticipant();

        StompTestClient first = connect(player);
        ParticipantConnectionChanged online = nextPresence(player);
        assertThat(online.connected()).isTrue();
        assertThat(online.sessionId()).isEqualTo(player.sessionId());

        StompTestClient second = connect(player);
        assertNoPresence(player);

        first.close();
        assertNoPresence(player);

        second.close();
        assertThat(nextPresence(player).connected()).isFalse();
        assertNoPresence(player);
    }

    // I21: goes red when every socket is closed (B would be closed too).
    @Test
    void I21_disconnect_closesTheSocketsOfThatPrincipalOnly() throws Exception {
        ParticipantPrincipal a = newParticipant();
        ParticipantPrincipal b = newParticipant();
        StompTestClient clientA = connect(a);
        StompTestClient clientB = connect(b);
        subscribe(clientA, a, "/topic/session." + a.sessionId());
        BlockingQueue<Frame> framesB = subscribe(clientB, b, "/topic/session." + b.sessionId());

        publisher.disconnect(a.getName());

        assertThat(clientA.awaitClosed(WAIT, TimeUnit.SECONDS)).isTrue();
        String type = uniqueType();
        publisher.publishAfterCommit(message(b.sessionId(), EnumSet.of(Audience.SESSION), null, type, new ProbeData("a", 1)));
        assertThat(next(framesB).headers().getFirst("event-type")).isEqualTo(type);
        assertThat(clientB.isConnected()).isTrue();
    }

    // I22: goes red when the listener is @EventListener (the rolled-back recovery closes the socket).
    @Test
    void I22_participantRecovered_closesTheSocketOnlyWhenTheTransactionCommits() throws Exception {
        ParticipantPrincipal player = newParticipant();
        StompTestClient client = connect(player);
        ParticipantRecovered recovered = new ParticipantRecovered(player.sessionId(), player.participantId(), Instant.now());

        assertThatThrownBy(() -> probe.publishEventAndFail(recovered)).isInstanceOf(IllegalStateException.class);
        assertThat(client.awaitClosed(1, TimeUnit.SECONDS)).as("rolled back: stays open").isFalse();

        probe.publishEvent(recovered);

        assertThat(client.awaitClosed(WAIT, TimeUnit.SECONDS)).as("committed: closed").isTrue();
    }

    // I25: goes red when a closed socket stays in the registry (the reconnect would not signal presence again).
    @Test
    void I25_afterDisconnect_theSameParticipantReconnectsAndPresenceIsTrueAgain() throws Exception {
        ParticipantPrincipal player = newParticipant();
        StompTestClient first = connect(player);
        assertThat(nextPresence(player).connected()).isTrue();

        publisher.disconnect(player.getName());
        assertThat(first.awaitClosed(WAIT, TimeUnit.SECONDS)).isTrue();
        assertThat(nextPresence(player).connected()).isFalse();

        StompTestClient second = connect(player);

        assertThat(second.isConnected()).isTrue();
        assertThat(nextPresence(player).connected()).isTrue();
    }
}
