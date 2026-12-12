package ua.nure.neurorobot.realtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.EnumSet;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.auth.service.AdminPrincipal;
import ua.nure.neurorobot.auth.service.ParticipantPrincipal;
import ua.nure.neurorobot.auth.service.ScreenPrincipal;
import ua.nure.neurorobot.realtime.StompTestClient.Frame;
import ua.nure.neurorobot.realtime.service.Audience;

/** Rows I07 to I12 and I24: who may subscribe where, and what happens to a refused frame. */
class SubscriptionIT extends AbstractRealtimeIT {

    // I07: goes red when marked sockets are not closed (no close), or the own topic is refused.
    @Test
    void I07_player_receivesOnTheOwnSessionTopic_anotherSessionIsRefusedAndClosed() throws Exception {
        ParticipantPrincipal player = newParticipant();
        StompTestClient client = connect(player);
        BlockingQueue<Frame> frames = subscribe(client, player, "/topic/session." + player.sessionId());
        String type = uniqueType();

        publisher.publishAfterCommit(message(player.sessionId(), EnumSet.of(Audience.SESSION), null, type, new ProbeData("a", 1)));

        assertThat(next(frames).headers().getFirst("event-type")).isEqualTo(type);

        client.subscribe("/topic/session." + UUID.randomUUID());

        assertRefusedAndClosed(client);
    }

    // I08: goes red when the admin topic is allowed to players.
    // The refused SUBSCRIBE must not be the first frame after CONNECTED: the live subscription first lets the server
    // finish writing CONNECTED, otherwise the ERROR frame can be queued behind that write and dropped by the close.
    @RepeatedTest(15)
    void I08_player_onTheAdminTopicOfItsOwnSession_isRefusedAndClosed() throws Exception {
        ParticipantPrincipal player = newParticipant();
        StompTestClient client = connect(player);
        subscribe(client, player, "/topic/session." + player.sessionId());

        client.subscribe("/topic/admin." + player.sessionId());

        assertRefusedAndClosed(client);
    }

    // I09: goes red when any /user/ prefix is accepted. Not the first frame after CONNECTED, see I08.
    @RepeatedTest(15)
    void I09_player_onALiteralUserPathOfAnotherUser_isRefusedAndClosed() throws Exception {
        ParticipantPrincipal player = newParticipant();
        ParticipantPrincipal other = newParticipant();
        StompTestClient client = connect(player);
        subscribe(client, player, "/topic/session." + player.sessionId());

        client.subscribe("/user/" + other.participantId() + "/queue/player");

        assertRefusedAndClosed(client);
    }

    // I10: goes red when the ownership check is skipped (the non-owner would be accepted).
    @Test
    void I10_admin_ownerReceivesOnBothTopics_nonOwnerIsRefused() throws Exception {
        UUID sessionId = UUID.randomUUID();
        AdminPrincipal owner = new AdminPrincipal(UUID.randomUUID(), "owner");
        AdminPrincipal stranger = new AdminPrincipal(UUID.randomUUID(), "stranger");
        when(access.isAdminOfSession(owner.adminId(), sessionId)).thenReturn(true);
        when(access.isAdminOfSession(stranger.adminId(), sessionId)).thenReturn(false);
        StompTestClient ownerClient = connect(owner);
        BlockingQueue<Frame> session = subscribe(ownerClient, owner, "/topic/session." + sessionId);
        BlockingQueue<Frame> admin = subscribe(ownerClient, owner, "/topic/admin." + sessionId);
        String type = uniqueType();

        publisher.publishAfterCommit(message(sessionId, EnumSet.of(Audience.SESSION, Audience.ADMIN), null, type, new ProbeData("a", 1)));

        assertThat(next(session).headers().getFirst("event-type")).isEqualTo(type);
        assertThat(next(admin).headers().getFirst("event-type")).isEqualTo(type);

        StompTestClient strangerClient = connect(stranger);
        strangerClient.subscribe("/topic/admin." + sessionId);

        assertRefusedAndClosed(strangerClient);
    }

    // I11: goes red when SCREEN is treated like ADMIN (the admin topic would be accepted).
    @Test
    void I11_screen_receivesOnTheScreenTopic_adminTopicIsRefused() throws Exception {
        UUID sessionId = UUID.randomUUID();
        ScreenPrincipal screen = new ScreenPrincipal(sessionId);
        StompTestClient client = connect(screen);
        BlockingQueue<Frame> frames = subscribe(client, screen, "/topic/screen." + sessionId);
        String type = uniqueType();

        publisher.publishAfterCommit(message(sessionId, EnumSet.of(Audience.SCREEN), null, type, new ProbeData("a", 1)));

        assertThat(next(frames).headers().getFirst("event-type")).isEqualTo(type);

        client.subscribe("/topic/admin." + sessionId);

        assertRefusedAndClosed(client);
    }

    // I12: goes red when SEND frames pass (the second subscriber would receive the text).
    @Test
    void I12_clientSend_isRefusedAndClosed_nobodyReceivesIt() throws Exception {
        ParticipantPrincipal sender = newParticipant();
        ParticipantPrincipal listener = newParticipant();
        String topic = "/topic/session." + fixture.sessionId();
        StompTestClient senderClient = connect(sender);
        StompTestClient listenerClient = connect(listener);
        subscribe(senderClient, sender, topic);
        BlockingQueue<Frame> heard = subscribe(listenerClient, listener, topic);

        senderClient.send(topic, "hello everybody");

        assertRefusedAndClosed(senderClient);
        assertNothing(heard);
    }

    // I24: goes red when a failing ownership check is caught and answered with true.
    @Test
    void I24_admin_whenTheResolverThrows_isRefusedAndClosed() throws Exception {
        UUID sessionId = UUID.randomUUID();
        AdminPrincipal admin = new AdminPrincipal(UUID.randomUUID(), "teacher");
        when(access.isAdminOfSession(any(), any())).thenThrow(new IllegalStateException("not implemented"));
        StompTestClient client = connect(admin);

        client.subscribe("/topic/admin." + sessionId);

        assertRefusedAndClosed(client);
    }
}
