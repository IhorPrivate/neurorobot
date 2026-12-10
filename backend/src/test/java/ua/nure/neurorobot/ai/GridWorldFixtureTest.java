package ua.nure.neurorobot.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.worlds.sdk.EnvironmentState;
import ua.nure.neurorobot.worlds.sdk.RunMode;
import ua.nure.neurorobot.worlds.sdk.StepResult;

/** The fixture stands in for feature 03, so it has to behave like the robotics contract; the proofs lean on it. */
class GridWorldFixtureTest {

    private final GridWorldFixture world = new GridWorldFixture();

    private static void assertRun(GreedyRun.Result r, int ticks, int collisions, int hazards, String label) {
        assertThat(r.success()).as(label + " success").isTrue();
        assertThat(r.ticks()).as(label + " ticks").isEqualTo(ticks);
        assertThat(r.collisions()).as(label + " collisions").isEqualTo(collisions);
        assertThat(r.hazards()).as(label + " hazards").isEqualTo(hazards);
        assertThat(r.revisits()).as(label + " revisits").isZero();
    }

    @Test
    void t57_referenceModels_giveTheTicksAndMistakesOfContractTen() {
        ModelSnapshot direct = TestConfigs.referenceDirect();
        ModelSnapshot hidden = TestConfigs.referenceHidden2();

        // goes red when the fixture swaps left and right: the reference robots would turn away from the goal
        assertRun(GreedyRun.run(world, direct, 1), 9, 0, 0, "direct level 1");
        assertRun(GreedyRun.run(world, direct, 2), 13, 0, 2, "direct level 2");
        assertRun(GreedyRun.run(world, hidden, 1), 9, 0, 0, "hidden level 1");
        assertRun(GreedyRun.run(world, hidden, 2), 13, 0, 2, "hidden level 2");
        assertRun(GreedyRun.run(world, TestConfigs.referenceDirectHazard(), 2), 13, 0, 0, "hazard sensor level 2");
    }

    @Test
    void t58_fixtureRules_startPosesCollisionLoopAndTickLimit() {
        // start poses of both levels, SCORED and TRAINING with seed 0, contract 16 state codes for the loop rule
        EnvironmentState trainingOne = world.initialState(0, 1, RunMode.TRAINING);
        assertThat(trainingOne.data()).containsEntry("x", 0).containsEntry("y", 4).containsEntry("heading", 1)
                .containsEntry("stage", 1).containsEntry("mode", "TRAINING");
        assertThat(trainingOne.data().get("visited")).isEqualTo(List.of(24));
        assertThat(trainingOne.data().get("seen")).isEqualTo(List.of());
        EnvironmentState trainingTwo = world.initialState(0, 2, RunMode.TRAINING);
        assertThat(trainingTwo.data()).containsEntry("x", 0).containsEntry("y", 6).containsEntry("stage", 2);
        EnvironmentState scoredOne = world.initialState(1001, 1, RunMode.SCORED);
        assertThat(scoredOne.data().get("seen")).isEqualTo(List.of(97L));
        assertThat(world.initialState(2002, 2, RunMode.SCORED).data().get("seen")).isEqualTo(List.of(772L));
        assertThat(world.initialState(5, 1, RunMode.SCORED).data()).containsEntry("x", 0).containsEntry("y", 4);

        // seed 5: a free cell that is not the goal, reproducible, and other seeds give other poses
        for (int stage = 1; stage <= 2; stage++) {
            List<String> rows = GridWorldFixture.mapRows(stage);
            EnvironmentState a = world.initialState(5, stage, RunMode.TRAINING);
            EnvironmentState b = world.initialState(5, stage, RunMode.TRAINING);
            assertThat(a).isEqualTo(b);
            assertThat(a.data()).containsEntry("stage", stage);
            Set<List<Object>> poses = new HashSet<>();
            for (long seed = 1; seed <= 40; seed++) {
                EnvironmentState s = world.initialState(seed, stage, RunMode.TRAINING);
                int x = (Integer) s.data().get("x");
                int y = (Integer) s.data().get("y");
                int h = (Integer) s.data().get("heading");
                char cell = rows.get(y).charAt(x);
                assertThat(cell).as("stage " + stage + " seed " + seed).isNotEqualTo('#').isNotEqualTo('G');
                assertThat(h).isBetween(0, 3);
                assertThat(s.data().get("visited")).isEqualTo(List.of(y * rows.get(0).length() + x));
                poses.add(List.of(x, y, h));
            }
            assertThat(poses.size()).isGreaterThan(5);
        }

        // a collision keeps the cell and takes the new heading; SCORED: the same blocked move again ends with LOOP
        StepResult collision = world.step(scoredOne, "MOVE_RIGHT");
        assertThat(collision.outcomes()).containsExactly("COLLISION", "STEP");
        assertThat(collision.mistakeDelta()).isEqualTo(1);
        assertThat(collision.reward()).isCloseTo(-0.32, within(1e-12));
        assertThat(collision.nextState().tick()).isEqualTo(1);
        assertThat(collision.nextState().data()).containsEntry("x", 0).containsEntry("y", 4).containsEntry("heading", 2);
        assertThat(collision.done()).isFalse();
        assertThat(collision.endReason()).isNull();
        StepResult blocked = world.step(collision.nextState(), "MOVE_FORWARD");
        assertThat(blocked.outcomes()).containsExactly("COLLISION", "STEP");
        assertThat(blocked.done()).isTrue();
        assertThat(blocked.success()).isFalse();
        assertThat(blocked.endReason()).isEqualTo("LOOP");
        assertThat(blocked.nextState().ended()).isTrue();
        assertThat(world.availableActions(blocked.nextState())).isEmpty();
        assertThat(world.availableActions(scoredOne)).containsExactly("MOVE_FORWARD", "MOVE_LEFT", "MOVE_RIGHT");
        assertThatThrownBy(() -> world.step(blocked.nextState(), "MOVE_FORWARD")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> world.step(scoredOne, "JUMP")).isInstanceOf(IllegalArgumentException.class);

        // TRAINING has no loop rule: the same blocked moves run on until the tick limit of the level
        int[] limits = {30, 50};
        for (int stage = 1; stage <= 2; stage++) {
            EnvironmentState state = world.initialState(0, stage, RunMode.TRAINING);
            StepResult step = world.step(state, "MOVE_RIGHT");
            for (int tick = 2; tick < limits[stage - 1]; tick++) {
                // goes red when the loop rule also applies in TRAINING: the second blocked move would end the run
                step = world.step(step.nextState(), "MOVE_FORWARD");
                assertThat(step.done()).as("stage " + stage + " tick " + tick).isFalse();
                assertThat(step.nextState().tick()).isEqualTo(tick);
            }
            step = world.step(step.nextState(), "MOVE_FORWARD");
            assertThat(step.done()).isTrue();
            assertThat(step.success()).isFalse();
            assertThat(step.endReason()).isEqualTo("TICK_LIMIT");
            assertThat(step.nextState().tick()).isEqualTo(limits[stage - 1]);
        }

        assertThat(world.createChallengeSeed(123, 1, 2)).isEqualTo(1001L);
        assertThat(world.createChallengeSeed(123, 2, 3)).isEqualTo(2002L);
        assertThat(world.theoreticalMinTicks(1001, 1)).isEqualTo(9);
        assertThat(world.theoreticalMinTicks(2002, 2)).isEqualTo(13);
    }
}
