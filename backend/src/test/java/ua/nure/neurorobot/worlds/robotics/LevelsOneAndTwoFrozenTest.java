package ua.nure.neurorobot.worlds.robotics;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.worlds.sdk.EnvironmentState;
import ua.nure.neurorobot.worlds.sdk.Observation;
import ua.nure.neurorobot.worlds.sdk.RunMode;
import ua.nure.neurorobot.worlds.sdk.StepResult;

/**
 * Levels 1 and 2 are byte-identical to version 1.0.0: one text of every state, observation and step result of fixed
 * runs, then the minimum and the scene of each level, hashed. The expected hash is the one of the code of 1.0.0.
 */
class LevelsOneAndTwoFrozenTest {

    private static final String TRACE_SHA_256 = "348ab4ac15c34bac34414549273bf0a42ec85b8eb9ebdce43309648bb440b66a";
    private static final String[] ACTIONS = {"MOVE_FORWARD", "MOVE_LEFT", "MOVE_RIGHT"};

    private final RoboticsWorld world = new RoboticsWorld();

    private void line(StringBuilder out, EnvironmentState state) {
        Observation o = world.observe(state);
        out.append(state).append('|').append(o.keys()).append('|').append(Arrays.toString(o.featureValues())).append('\n');
    }

    /** Walks from the start state; the action of step t is (a * t + b) mod 3. */
    private void walk(StringBuilder out, EnvironmentState start, int a, int b) {
        EnvironmentState state = start;
        line(out, state);
        for (int t = 0; t < 60 && !state.ended(); t++) {
            StepResult r = world.step(state, ACTIONS[Math.floorMod(a * t + b, 3)]);
            out.append(r.outcomes()).append('|').append(r.reward()).append('|').append(r.mistakeDelta()).append('|')
                    .append(r.success()).append('|').append(r.done()).append('|').append(r.endReason()).append('\n');
            state = r.nextState();
            line(out, state);
        }
    }

    @Test
    @DisplayName("W19 levels 1 and 2: states, observations, step results, minima and scenes hash to the value of 1.0.0")
    void levelsOneAndTwo_behaveAsInVersionOne() throws NoSuchAlgorithmException {
        StringBuilder out = new StringBuilder();
        for (int stage = 1; stage <= 2; stage++) {
            long challenge = world.createChallengeSeed(7L, stage, 1);
            for (int a = 0; a < 3; a++) {
                for (int b = 0; b < 3; b++) {
                    walk(out, world.initialState(challenge, stage, RunMode.SCORED), a, b);
                }
            }
            for (long seed = 0; seed <= 200; seed++) {
                walk(out, world.initialState(seed, stage, RunMode.TRAINING), (int) (seed % 3), (int) (seed % 5));
            }
            out.append(world.theoreticalMinTicks(challenge, stage)).append('|').append(world.scene(challenge, stage))
                    .append('\n');
        }
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(out.toString().getBytes(StandardCharsets.UTF_8));

        assertThat(out.toString().split("\n").length).isEqualTo(28830);
        assertThat(HexFormat.of().formatHex(hash)).isEqualTo(TRACE_SHA_256);
        // red when a random start draws a map number on every level (one more nextInt)
    }
}
