package ua.nure.neurorobot.attempts;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import ua.nure.neurorobot.realtime.StompTestClient;
import ua.nure.neurorobot.realtime.StompTestClient.Frame;
import ua.nure.neurorobot.simulation.ReferenceModels;

/** Row T52: the order of the messages of one run on the pupil's queue, over a real STOMP connection. */
class AttemptRealtimeIT extends AttemptItSupport {

    @Test
    @DisplayName("T52 /user/queue/player gets attempt.step 1..9 in order, then attempt.finished with the version after the start and the coins of the row; nothing of the run after it")
    void stomp_aRun_deliversTheStepsInOrderAndThenTheEnd() throws Exception {
        // red when attempt.finished is published before the last step (the order check fails)
        Lesson lesson = newLesson();
        Player pupil = join(lesson, "Pupil1", ReferenceModels.ref());
        startSession(lesson);
        StompTestClient client = connect(pupil);
        BlockingQueue<Frame> frames = subscribeLive(client, pupil, "/user/queue/player");
        long before = participantVersion(pupil.id());

        HttpResponse<String> started = startRaw(pupil, UUID.randomUUID(), before);
        assertThat(started.statusCode()).as(started.body()).isEqualTo(201);
        UUID attemptId = UUID.fromString(tree(started).path("attempt").path("id").asString());
        long startVersion = tree(started).path("stateVersion").asLong();

        List<String> types = new ArrayList<>();
        List<Integer> stepNos = new ArrayList<>();
        JsonNode finished = null;
        while (finished == null) {
            Frame frame = nextFrame(frames);
            String type = frame.headers().getFirst("event-type");
            if (type == null || !type.startsWith("attempt.")) {
                continue;
            }
            JsonNode envelope = JSON.readTree(frame.body());
            assertThat(envelope.path("type").asString()).isEqualTo(type);
            types.add(type);
            if ("attempt.step".equals(type)) {
                JsonNode data = envelope.path("data");
                assertThat(data.path("attemptId").asString()).isEqualTo(attemptId.toString());
                assertThat(data.path("participantId").asString()).isEqualTo(pupil.id().toString());
                assertThat(data.path("stageNo").asInt()).isEqualTo(1);
                assertThat(data.path("attemptNo").asInt()).isEqualTo(1);
                stepNos.add(data.path("step").path("stepNo").asInt());
            } else {
                finished = envelope.path("data");
            }
        }

        assertThat(stepNos).containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9);
        assertThat(types).hasSize(10);
        assertThat(types.get(9)).isEqualTo("attempt.finished");
        assertThat(finished.path("stateVersion").asLong()).isEqualTo(startVersion + 1);
        assertThat(finished.path("attempt").path("id").asString()).isEqualTo(attemptId.toString());
        assertThat(finished.path("attempt").path("status").asString()).isEqualTo("SUCCESS");
        assertThat(finished.path("coinsEarned").asInt()).isEqualTo(attemptRow(attemptId).get("coins_earned"));
        assertThat(finished.path("walletBalance").asInt()).isEqualTo(balance(pupil.id()));

        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(1500);
        while (System.nanoTime() < deadline) {
            Frame late = frames.poll(200, TimeUnit.MILLISECONDS);
            if (late != null) {
                assertThat(late.headers().getFirst("event-type")).as("nothing of the run after attempt.finished")
                        .doesNotStartWith("attempt.");
            }
        }
    }
}
