package ua.nure.neurorobot.realtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.auth.service.AdminPrincipal;
import ua.nure.neurorobot.auth.service.ParticipantPrincipal;
import ua.nure.neurorobot.auth.service.ScreenPrincipal;
import ua.nure.neurorobot.realtime.StompTestClient.Frame;
import ua.nure.neurorobot.realtime.service.Audience;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;

/** Rows I13 to I19: what is published, when, to whom and in which form. */
class PublicationIT extends AbstractRealtimeIT {

    private RealtimeMessage toSession(String type, int number) {
        return message(fixture.sessionId(), EnumSet.of(Audience.SESSION), null, type, new ProbeData("n", number));
    }

    // I13: goes red when the message is sent at the call, before the transaction commits.
    @Test
    void I13_nothingArrivesBeforeTheCommit_theMessageArrivesAfterIt() throws Exception {
        ParticipantPrincipal player = newParticipant();
        BlockingQueue<Frame> frames = subscribe(connect(player), player, "/topic/session." + player.sessionId());
        String type = uniqueType();
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<?> transaction = executor.submit(() -> {
                probe.publishAndWait(toSession(type, 1), entered, release);
                return null;
            });
            assertThat(entered.await(WAIT, TimeUnit.SECONDS)).as("the transaction published").isTrue();

            assertNothing(frames);

            release.countDown();
            transaction.get(WAIT, TimeUnit.SECONDS);
            assertThat(next(frames).headers().getFirst("event-type")).isEqualTo(type);
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    // I14: goes red when the message is sent before the commit (it would arrive although the transaction failed).
    @Test
    void I14_aRolledBackTransactionSendsNothing_theNextCommittedMessageArrives() throws Exception {
        ParticipantPrincipal player = newParticipant();
        BlockingQueue<Frame> frames = subscribe(connect(player), player, "/topic/session." + player.sessionId());
        String lost = uniqueType();
        String kept = uniqueType();

        assertThatThrownBy(() -> probe.publishAndFail(toSession(lost, 1))).isInstanceOf(IllegalStateException.class);
        assertNothing(frames);

        probe.publishAndCommit(toSession(kept, 2));

        assertThat(next(frames).headers().getFirst("event-type")).isEqualTo(kept);
    }

    // I15: goes red when sessionVersion is renamed, or the event-type header is dropped.
    @Test
    void I15_theBodyIsTheEnvelope_theHeadersCarryTheType() throws Exception {
        ParticipantPrincipal player = newParticipant();
        BlockingQueue<Frame> frames = subscribe(connect(player), player, "/topic/session." + player.sessionId());
        String type = uniqueType();
        when(versions.currentVersion(player.sessionId())).thenReturn(42L);

        publisher.publishAfterCommit(message(player.sessionId(), EnumSet.of(Audience.SESSION), null, type, new ProbeData("hello", 7)));

        Frame frame = next(frames);
        Map<String, Object> body = json(frame);
        assertThat(body).containsOnlyKeys("id", "type", "at", "sessionVersion", "data");
        assertThat(UUID.fromString((String) body.get("id"))).isNotNull();
        assertThat(body.get("type")).isEqualTo(type);
        assertThat(Instant.parse((String) body.get("at"))).isBetween(Instant.now().minusSeconds(60), Instant.now().plusSeconds(60));
        assertThat(((Number) body.get("sessionVersion")).longValue()).isEqualTo(42L);
        assertThat(body.get("data")).isEqualTo(Map.of("text", "hello", "number", 7));
        assertThat(frame.headers().getFirst("event-type")).isEqualTo(type);
        assertThat(frame.headers().getFirst("content-type")).startsWith("application/json");
    }

    // I16: goes red when a PLAYER message is sent to the session topic (B would receive it, or A not on the queue).
    @Test
    void I16_aPlayerMessage_reachesOnlyItsAddressee() throws Exception {
        ParticipantPrincipal a = newParticipant();
        ParticipantPrincipal b = newParticipant();
        BlockingQueue<Frame> forA = subscribe(connect(a), a, "/user/queue/player");
        BlockingQueue<Frame> forB = subscribe(connect(b), b, "/user/queue/player");
        String type = uniqueType();

        publisher.publishAfterCommit(message(fixture.sessionId(), EnumSet.of(Audience.PLAYER), a.participantId(), type, new ProbeData("a", 1)));

        assertThat(next(forA).headers().getFirst("event-type")).isEqualTo(type);
        assertNothing(forB);
    }

    // I17: goes red when only the first audience is served, or the screen is served too.
    @Test
    void I17_aMultiAudienceMessage_reachesEachAudienceWithTheSameId_notTheScreen() throws Exception {
        ParticipantPrincipal player = newParticipant();
        AdminPrincipal admin = new AdminPrincipal(UUID.randomUUID(), "teacher");
        ScreenPrincipal screen = new ScreenPrincipal(player.sessionId());
        when(access.isAdminOfSession(admin.adminId(), player.sessionId())).thenReturn(true);
        BlockingQueue<Frame> playerFrames = subscribe(connect(player), player, "/topic/session." + player.sessionId());
        BlockingQueue<Frame> adminFrames = subscribe(connect(admin), admin, "/topic/admin." + player.sessionId());
        BlockingQueue<Frame> screenFrames = subscribe(connect(screen), screen, "/topic/screen." + player.sessionId());
        String type = uniqueType();

        publisher.publishAfterCommit(message(player.sessionId(), EnumSet.of(Audience.SESSION, Audience.ADMIN), null, type, new ProbeData("a", 1)));

        Object playerEventId = json(next(playerFrames)).get("id");
        Object adminEventId = json(next(adminFrames)).get("id");
        assertThat(playerEventId).isNotNull().isEqualTo(adminEventId);
        assertNothing(screenFrames);
    }

    // I18: goes red when publish order is not preserved (some pair of the 20 would swap) or frames go missing.
    @Test
    void I18_twentyMessages_arriveInTheOrderTheyWerePublished() throws Exception {
        ParticipantPrincipal player = newParticipant();
        BlockingQueue<Frame> frames = subscribe(connect(player), player, "/topic/session." + player.sessionId());
        // The server confirms a SUBSCRIBE before the broker may have registered it: publish probes until one arrives.
        String probeType = uniqueType();
        boolean ready = false;
        for (int attempt = 0; attempt < 50 && !ready; attempt++) {
            publisher.publishAfterCommit(message(player.sessionId(), EnumSet.of(Audience.SESSION), null, probeType, new ProbeData("probe", -1)));
            ready = frames.poll(200, TimeUnit.MILLISECONDS) != null;
        }
        assertThat(ready).as("the subscription is live").isTrue();
        while (frames.poll(500, TimeUnit.MILLISECONDS) != null) {
            // drain the remaining probes
        }
        String type = uniqueType();

        for (int i = 0; i < 20; i++) {
            publisher.publishAfterCommit(toSession(type, i));
        }

        List<Integer> received = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            Frame frame = frames.poll(WAIT, TimeUnit.SECONDS);
            if (frame == null) {
                break;
            }
            Map<?, ?> data = (Map<?, ?>) json(frame).get("data");
            received.add(((Number) data.get("number")).intValue());
        }
        assertThat(received).as("numbers received, in arrival order")
                .containsExactly(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19);
    }

    // I19: goes red when the coalescer is bypassed (five messages would arrive).
    @Test
    void I19_fiveCoalescedCalls_giveOneMessageWithTheLastData() throws Exception {
        ParticipantPrincipal player = newParticipant();
        BlockingQueue<Frame> frames = subscribe(connect(player), player, "/topic/session." + player.sessionId());
        String type = uniqueType();
        String key = "leaderboard-" + UUID.randomUUID();

        for (int i = 1; i <= 5; i++) {
            publisher.publishCoalesced(key, Duration.ofMillis(500).toMillis(), toSession(type, i));
        }

        Map<?, ?> data = (Map<?, ?>) json(next(frames)).get("data");
        assertThat(((Number) data.get("number")).intValue()).isEqualTo(5);
        assertNothing(frames);
    }
}
