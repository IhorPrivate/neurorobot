package ua.nure.neurorobot.attempts;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import ua.nure.neurorobot.simulation.ReferenceModels;
import ua.nure.neurorobot.simulation.SimulationStep;
import ua.nure.neurorobot.worlds.sdk.RunMode;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;

/** Row T45: the replay of a finished attempt is the run of the frozen model, bit for bit. */
class AttemptReplayIT extends AttemptItSupport {

    @Test
    @DisplayName("T45 the replay after the end equals a fresh run of the frozen model in the registry world: bitwise observation and Q-values, rewards after money4, state, digest, scene, minimum ticks")
    void replay_afterTheEnd_isTheFreshRunBitForBit() throws Exception {
        // red when Q-values are rounded to 4 places when stored (the bits differ from the fresh run)
        Lesson lesson = newLesson();
        Player pupil = join(lesson, "Pupil1", ReferenceModels.ref());
        startSession(lesson);
        UUID attemptId = startAttempt(pupil);
        awaitStatus(attemptId, "SUCCESS");

        HttpResponse<String> response = playerGet(pupil, PLAYER + "/attempts/" + attemptId + "/replay");

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        JsonNode replay = tree(response);
        List<SimulationStep> fresh = plainRun(pupil.id(), attemptId);
        WorldAdapter world = worldOf(attemptId);
        Map<String, Object> row = attemptRow(attemptId);
        long seed = (Long) row.get("environment_seed");

        assertThat(replay.path("attempt").path("id").asString()).isEqualTo(attemptId.toString());
        assertThat(replay.path("attempt").path("status").asString()).isEqualTo("SUCCESS");
        assertThat(replay.path("model").path("id").asString()).isEqualTo(modelOf.get(pupil.id()).toString());
        assertThat(replay.path("model").path("sha256").asString()).isEqualTo(ReferenceModels.ref().hash());
        assertThat(replay.path("worldKey").asString()).isEqualTo("robotics");
        assertThat(replay.path("worldVersion").asString()).isEqualTo("1.0.0");
        assertThat(replay.path("environmentSeed").asLong()).isEqualTo(seed);
        assertThat(replay.path("environmentDigest").asString()).isEqualTo(world.environmentDigest(seed, 1));
        assertThat(replay.path("tickIntervalMs").asInt()).isEqualTo(400);
        assertThat(replay.path("theoreticalMinTicks").asInt()).isEqualTo(world.theoreticalMinTicks(seed, 1));
        assertThat(replay.path("scene")).isEqualTo(JSON.valueToTree(world.scene(seed, 1)));
        assertThat(replay.path("initialState").path("tick").asInt()).isZero();
        assertThat(replay.path("initialState").path("data")).isEqualTo(JSON.valueToTree(world.initialState(seed, 1, RunMode.SCORED).data()));

        JsonNode steps = replay.path("steps");
        assertThat(steps.size()).isEqualTo(fresh.size()).isEqualTo(9);
        for (int i = 0; i < fresh.size(); i++) {
            SimulationStep expected = fresh.get(i);
            JsonNode step = steps.get(i);
            String at = "step " + (i + 1);
            assertThat(step.path("stepNo").asInt()).as(at).isEqualTo(i + 1);
            assertThat(step.path("action").asString()).as(at).isEqualTo(expected.action());
            assertSameBits(doubles(step.path("observation")), expected.observation(), at + " observation");
            assertSameBits(doubles(step.path("qValues")), expected.qValues(), at + " Q-values");
            assertThat(step.path("reward").asDouble()).as(at + " reward").isEqualTo(money4(expected.reward()).doubleValue());
            assertThat(step.path("events")).as(at + " events").isEqualTo(JSON.valueToTree(expected.outcomes()));
            assertThat(step.path("mistakesDelta").asInt()).as(at).isEqualTo(expected.mistakeDelta());
            assertThat(step.path("state").path("tick").asInt()).as(at).isEqualTo(expected.after().environment().tick());
            assertThat(step.path("state").path("ended").asBoolean()).as(at).isEqualTo(expected.after().environment().ended());
            assertThat(step.path("state").path("data")).as(at + " state data")
                    .isEqualTo(JSON.valueToTree(expected.after().environment().data()));
        }
        assertThat(assertStoredStepsAreThePlainRun(pupil.id(), attemptId)).isEqualTo(9);
    }
}
