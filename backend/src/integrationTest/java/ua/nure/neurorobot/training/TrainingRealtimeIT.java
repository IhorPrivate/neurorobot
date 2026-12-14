package ua.nure.neurorobot.training;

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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import ua.nure.neurorobot.realtime.StompTestClient;
import ua.nure.neurorobot.realtime.StompTestClient.Frame;
import ua.nure.neurorobot.realtime.service.Audience;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;

/** Rows I22 and I23: what the clients hear of a training job. */
class TrainingRealtimeIT extends AbstractTrainingIT {

    private static final String PROBE = "it.probe";

    @Value("${neurorobot.public-base-url}")
    private String publicBaseUrl;

    private final List<StompTestClient> clients = new ArrayList<>();

    @AfterEach
    void closeClients() {
        clients.forEach(StompTestClient::close);
        clients.clear();
    }

    private StompTestClient connect(String role, String cookie) throws Exception {
        URI base = URI.create(publicBaseUrl.trim());
        String origin = base.getScheme() + "://" + base.getRawAuthority();
        StompTestClient client = StompTestClient.connect("ws://localhost:" + uri("/").getPort() + "/ws?role=" + role, cookie, origin);
        clients.add(client);
        return client;
    }

    /** Subscribes and waits until the subscription is live: probes go out until one arrives, then they are drained. */
    private BlockingQueue<Frame> subscribe(StompTestClient client, String destination, UUID sessionId, Audience audience, UUID participantId)
            throws InterruptedException {
        BlockingQueue<Frame> frames = client.subscribe(destination);
        RealtimeMessage probe = new RealtimeMessage(sessionId, Set.of(audience), participantId, PROBE, Map.of("probe", true));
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

    /** The event types of the frames that arrive until training.finished (or the wait ends), without probes. */
    private static List<String> typesUntilFinished(BlockingQueue<Frame> frames, List<Json> bodies) throws InterruptedException {
        List<String> types = new ArrayList<>();
        long deadline = System.nanoTime() + WAIT * 1_000_000_000L;
        while (System.nanoTime() < deadline) {
            Frame frame = frames.poll(500, TimeUnit.MILLISECONDS);
            if (frame == null) {
                continue;
            }
            String type = frame.headers().getFirst("event-type");
            if (PROBE.equals(type)) {
                continue;
            }
            types.add(type);
            bodies.add(json(frame.body()));
            if ("training.finished".equals(type)) {
                break;
            }
        }
        return types;
    }

    // red when the PLAYER audience is removed from the messages (the owner hears nothing) or the ADMIN one (the teacher hears nothing)
    @Test
    @DisplayName("I22 the owner gets training.progress and training.finished on /user/queue/player, the admin on /topic/admin.{id}; another player gets nothing")
    void I22_stomp() throws Exception {
        Sess session = newSession();
        Player owner = join(session, "Ada");
        Player other = join(session, "Bob");
        start(session);
        StompTestClient ownerClient = connect("player", "nr_player=" + owner.token());
        StompTestClient otherClient = connect("player", "nr_player=" + other.token());
        StompTestClient adminClient = connect("admin", "nr_admin=" + admin.token());
        BlockingQueue<Frame> ownerFrames = subscribe(ownerClient, "/user/queue/player", session.id(), Audience.PLAYER, owner.id());
        BlockingQueue<Frame> otherFrames = subscribe(otherClient, "/user/queue/player", session.id(), Audience.PLAYER, other.id());
        BlockingQueue<Frame> adminFrames = subscribe(adminClient, "/topic/admin." + session.id(), session.id(), Audience.ADMIN, null);

        UUID jobId = startJobId(owner, DEMO, EXPLORER);

        List<Json> ownerBodies = new ArrayList<>();
        List<String> ownerTypes = typesUntilFinished(ownerFrames, ownerBodies);
        List<Json> adminBodies = new ArrayList<>();
        List<String> adminTypes = typesUntilFinished(adminFrames, adminBodies);
        assertThat(ownerTypes).contains("training.progress", "model.updated").endsWith("training.finished");
        assertThat(adminTypes).contains("training.progress").endsWith("training.finished");
        for (List<Json> bodies : List.of(ownerBodies, adminBodies)) {
            Json progress = bodies.stream().filter(b -> "training.progress".equals(b.get("type").text())).findFirst().orElseThrow();
            assertThat(progress.get("data").get("jobId").uuid()).isEqualTo(jobId);
            assertThat(progress.get("data").get("participantId").uuid()).isEqualTo(owner.id());
            Json finished = bodies.get(bodies.size() - 1);
            assertThat(finished.get("data").get("job").get("id").uuid()).isEqualTo(jobId);
            assertThat(finished.get("data").get("job").get("status").text()).isEqualTo("COMPLETED");
        }
        Frame stray = otherFrames.poll(1500, TimeUnit.MILLISECONDS);
        while (stray != null) {
            assertThat(String.valueOf(stray.headers().getFirst("event-type"))).doesNotStartWith("training.");
            stray = otherFrames.poll(300, TimeUnit.MILLISECONDS);
        }
    }

    // red when a message is published before the transaction commits: a refused start would leave a training.* message
    @Test
    @DisplayName("I23 a start that fails with 422 publishes no training.* message and stores no training_started row")
    void I23_failedStartPublishesNothing() throws Exception {
        Sess session = newSession();
        Player player = join(session, "Ada");
        start(session);

        problem(train(player, SMALL, EXPLORER), 422, "PACK_NOT_AVAILABLE");

        assertThat(published(session.id(), "training.")).isEmpty();
        assertThat(journalTypes(player)).doesNotContain("training_started");
        assertThat(jobCount(player.id())).isZero();
        assertThat(purchaseCount(player.id())).isZero();
    }

    /** One session with a job held before the real listener sees episode 5; the admin ends the session with the command. */
    private void noProgressAfterFinished(String command) throws Exception {
        gate.reset();
        int finishedBefore = gate.finishedCalls();
        Sess session = newSession(newAdmin());
        Player owner = join(session, "Ada");
        start(session);
        TrainingGate.Hold hold = gate.holdBefore(5);
        UUID jobId = startJobId(owner, DEMO, EXPLORER);
        await("the job is held before episode 5", () -> hold.arrivals() >= 1);
        StompTestClient ownerClient = connect("player", "nr_player=" + owner.token());
        StompTestClient adminClient = connect("admin", "nr_admin=" + session.admin.token());
        BlockingQueue<Frame> ownerFrames = subscribe(ownerClient, "/user/queue/player", session.id(), Audience.PLAYER, owner.id());
        BlockingQueue<Frame> adminFrames = subscribe(adminClient, "/topic/admin." + session.id(), session.id(), Audience.ADMIN, null);

        command(session, command);

        List<String> ownerTypes = typesUntilFinished(ownerFrames, new ArrayList<>());
        List<String> adminTypes = typesUntilFinished(adminFrames, new ArrayList<>());
        assertThat(ownerTypes).endsWith("training.finished");
        assertThat(adminTypes).endsWith("training.finished");
        hold.letAll();
        await("the released run has returned", () -> gate.finishedCalls() > finishedBefore);

        for (BlockingQueue<Frame> frames : List.of(ownerFrames, adminFrames)) {
            Frame stray = frames.poll(1500, TimeUnit.MILLISECONDS);
            while (stray != null) {
                String type = String.valueOf(stray.headers().getFirst("event-type"));
                assertThat(type).as("a frame after training.finished").doesNotStartWith("training.");
                stray = frames.poll(300, TimeUnit.MILLISECONDS);
            }
        }
        List<String> order = published(session.id(), "training.").stream().map(RealtimeMessage::type).toList();
        assertThat(order).isNotEmpty().endsWith("training.finished");
        assertThat(order.stream().filter("training.finished"::equals).count()).isEqualTo(1L);
        assertThat(jobRow(jobId).get("status")).isEqualTo("CANCELLED");
        assertThat(jobRow(jobId).get("error_code")).isEqualTo("SESSION_FINISHED");
    }

    // red when the episode event is published directly in onEpisode instead of through runUnlessRequested
    @Test
    @DisplayName("I25 no training.progress follows training.finished (FINISH and CANCEL), on both STOMP destinations and in the publisher order")
    void I25_noProgressAfterFinished() throws Exception {
        noProgressAfterFinished("finish");
        noProgressAfterFinished("cancel");
    }
}
