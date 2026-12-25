package ua.nure.neurorobot.worlds.robotics;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import ua.nure.neurorobot.worlds.sdk.EnvironmentState;
import ua.nure.neurorobot.worlds.sdk.RunMode;
import ua.nure.neurorobot.worlds.sdk.ScoreResult;
import ua.nure.neurorobot.worlds.sdk.ScoredRun;
import ua.nure.neurorobot.worlds.sdk.StepResult;

/**
 * Shared helpers of the robotics tests: plays a path of letters (F forward, L left, R right) through the public
 * {@code WorldAdapter} port and keeps every step result.
 */
final class Play {

    private static final RoboticsWorld MANIFEST_WORLD = new RoboticsWorld();

    private Play() {}

    /** One played run: the start state and the result of every step. */
    record Run(EnvironmentState start, List<StepResult> steps) {

        StepResult last() {
            return steps.get(steps.size() - 1);
        }

        int ticks() {
            return last().nextState().tick();
        }

        int counter(String key) {
            return (Integer) last().nextState().data().get(key);
        }
    }

    static String action(char letter) {
        return switch (letter) {
            case 'F' -> "MOVE_FORWARD";
            case 'L' -> "MOVE_LEFT";
            case 'R' -> "MOVE_RIGHT";
            default -> throw new IllegalArgumentException("unknown path letter " + letter);
        };
    }

    static long challengeSeed(int stage) {
        return MANIFEST_WORLD.manifest().levels().get(stage - 1).challengeSeed();
    }

    /** Plays the path from the initial state of the given seed and mode. */
    static Run play(RoboticsWorld world, int stage, RunMode mode, long seed, String path) {
        EnvironmentState start = world.initialState(seed, stage, mode);
        EnvironmentState state = start;
        List<StepResult> steps = new ArrayList<>();
        for (char letter : path.toCharArray()) {
            StepResult result = world.step(state, action(letter));
            steps.add(result);
            state = result.nextState();
        }
        return new Run(start, steps);
    }

    /** Plays the path in a SCORED run of the level's challenge seed. */
    static Run scored(RoboticsWorld world, int stage, String path) {
        return play(world, stage, RunMode.SCORED, challengeSeed(stage), path);
    }

    /** The facts of a finished run, as the attempts module hands them to scoring. */
    static ScoredRun scoredRun(int stage, Run run) {
        return new ScoredRun(
                run.last().success(),
                run.ticks(),
                run.counter("collisions"),
                run.counter("dangerousDecisions"),
                run.counter("otherMistakes"),
                challengeSeed(stage),
                stage);
    }

    /** Asserts quality, speed and combined by value and by scale 3. */
    static void assertScore(ScoreResult score, String quality, String speed, String combined) {
        assertThat(score.success()).isTrue();
        assertThat(score.quality()).isEqualByComparingTo(quality);
        assertThat(score.speed()).isEqualByComparingTo(speed);
        assertThat(score.combined()).isEqualByComparingTo(combined);
        assertThat(score.quality().scale()).isEqualTo(3);
        assertThat(score.speed().scale()).isEqualTo(3);
        assertThat(score.combined().scale()).isEqualTo(3);
    }
}
