package ua.nure.neurorobot.sessions;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import ua.nure.neurorobot.realtime.StompTestClient;
import ua.nure.neurorobot.realtime.StompTestClient.Frame;
import ua.nure.neurorobot.realtime.service.Audience;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;

/**
 * Rows I18 and I19: the session messages of the commands over a real STOMP connection of the real admin, and the
 * ownership rule that the realtime module leans on.
 */
class SessionRealtimeIT extends SessionItSupport {

    private static final String PROBE = "it.probe";

    @Autowired
    private RealtimePublisher publisher;

    @Value("${neurorobot.public-base-url}")
    private String publicBaseUrl;

    private final List<StompTestClient> clients = new ArrayList<>();

    @AfterEach
    void closeClients() {
        clients.forEach(StompTestClient::close);
        clients.clear();
    }

    private StompTestClient connect(Admin who) throws Exception {
        URI base = URI.create(publicBaseUrl.trim());
        String origin = base.getScheme() + "://" + base.getRawAuthority();
        StompTestClient client = StompTestClient.connect("ws://localhost:" + uri("/").getPort() + "/ws?role=admin",
                "nr_admin=" + who.token(), origin);
        clients.add(client);
        return client;
    }

    /** Subscribes and waits until the subscription is live: probe messages go out until one arrives, then they are drained. */
    private BlockingQueue<Frame> subscribe(StompTestClient client, UUID sessionId, String destination, Audience audience)
            throws InterruptedException {
        BlockingQueue<Frame> frames = client.subscribe(destination);
        RealtimeMessage probe = new RealtimeMessage(sessionId, Set.of(audience), null, PROBE, Map.of("probe", true));
        boolean live = false;
        for (int attempt = 0; attempt < 50 && !live; attempt++) {
            publisher.publishAfterCommit(probe);
            live = frames.poll(200, TimeUnit.MILLISECONDS) != null;
        }
        assertThat(live).as("subscription to " + destination + " live").isTrue();
        while (frames.poll(300, TimeUnit.MILLISECONDS) != null) {
            // drain the remaining probes
        }
        return frames;
    }

    /** The next frame that is not a probe. */
    private static Frame next(BlockingQueue<Frame> frames) throws InterruptedException {
        long deadline = System.nanoTime() + WAIT * 1_000_000_000L;
        while (System.nanoTime() < deadline) {
            Frame frame = frames.poll(1, TimeUnit.SECONDS);
            if (frame != null && !PROBE.equals(frame.headers().getFirst("event-type"))) {
                return frame;
            }
        }
        throw new AssertionError("no frame within " + WAIT + " s");
    }

    private static void assertEnvelope(Frame frame, String type, long version) {
        Json envelope = json(frame.body());
        assertThat(frame.headers().getFirst("event-type")).isEqualTo(type);
        assertThat(envelope.get("type").text()).isEqualTo(type);
        assertThat(envelope.get("sessionVersion").number()).as("envelope sessionVersion").isEqualTo(version);
        assertThat(envelope.get("data").get("session").get("version").number()).as("data.session.version").isEqualTo(version);
    }

    // red when: the message is registered before the version increment (sessionVersion lags behind data.session.version),
    // a command sends another event type, change or outcome, or the event-type header is missing
    @Test
    void I18_adminSubscribedToTheSessionTopic_receivesStartPauseFinishWithTheNewVersion() throws Exception {
        Created session = newSession();
        StompTestClient client = connect(admin);
        BlockingQueue<Frame> frames = subscribe(client, session.id(), "/topic/session." + session.id(), Audience.SESSION);

        run(session.id(), "start", 0);
        Frame started = next(frames);
        assertEnvelope(started, "session.updated", 1);
        assertThat(json(started.body()).get("data").get("change").text()).isEqualTo("STARTED");
        assertThat(json(started.body()).get("data").get("session").get("status").text()).isEqualTo("ACTIVE");

        pause(session.id(), 1, "Eyes on me");
        Frame paused = next(frames);
        assertEnvelope(paused, "session.paused", 2);
        assertThat(json(paused.body()).get("data").get("session").get("paused").bool()).isTrue();
        assertThat(json(paused.body()).get("data").get("session").get("pauseMessage").text()).isEqualTo("Eyes on me");

        run(session.id(), "finish", 2);
        Frame finished = next(frames);
        assertEnvelope(finished, "session.finished", 3);
        assertThat(json(finished.body()).get("data").get("outcome").text()).isEqualTo("FINISHED");
        assertThat(json(finished.body()).get("data").get("session").get("status").text()).isEqualTo("FINISHED");
        assertThat(json(finished.body()).get("at").isNull()).isFalse();
        assertThat(json(finished.body()).get("id").isNull()).isFalse();
    }

    // red when: SubscriptionAuthorizer cannot rely on isAdminOfSession (it answers true for every admin, or never)
    @Test
    void I19_adminTopic_ownerMaySubscribe_anotherAdminGetsAnError() throws Exception {
        Created session = newSession();
        StompTestClient owner = connect(admin);

        BlockingQueue<Frame> frames = subscribe(owner, session.id(), "/topic/admin." + session.id(), Audience.ADMIN);

        publisher.publishAfterCommit(new RealtimeMessage(session.id(), Set.of(Audience.ADMIN), null, "it.after", Map.of("n", 1)));
        assertThat(next(frames).headers().getFirst("event-type")).isEqualTo("it.after");

        StompTestClient stranger = connect(newAdmin());
        BlockingQueue<Frame> refused = stranger.subscribe("/topic/admin." + session.id());

        // The ERROR frame is best effort (a write in flight can drop it): close and no delivery are guaranteed.
        assertThat(stranger.awaitClosed(WAIT, TimeUnit.SECONDS)).as("socket closed").isTrue();
        var error = stranger.awaitError(1, TimeUnit.SECONDS);
        if (error != null) {
            assertThat(error.getFirst("message")).as("ERROR frame message").contains("Access denied");
        }
        assertThat(refused.poll(0, TimeUnit.SECONDS)).as("message delivered on the refused destination").isNull();
    }
}
