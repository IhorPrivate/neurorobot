package ua.nure.neurorobot.worlds.robotics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.worlds.sdk.EnvironmentState;
import ua.nure.neurorobot.worlds.sdk.RunMode;
import ua.nure.neurorobot.worlds.sdk.StepResult;

/** The step rules of contract section 6, one rule per test. */
class StepRulesTest {

    private static final double TOLERANCE = 1e-12;

    private final RoboticsWorld world = new RoboticsWorld();


    @Test
    @DisplayName("T15 level 1 SCORED F,L,F,F: the 4th step bumps the wall (1,1), keeps (1,2) N and ends with LOOP")
    void scored_collisionThenBlockedForward_endsWithLoop() {
        Play.Run run = Play.scored(world, 1, "FLFF");
        StepResult fourth = run.steps().get(3);

        assertThat(fourth.outcomes()).containsExactly("COLLISION", "STEP");
        assertThat(fourth.mistakeDelta()).isEqualTo(1);
        assertThat(fourth.nextState().data().get("x")).isEqualTo(1);
        assertThat(fourth.nextState().data().get("y")).isEqualTo(2);
        assertThat(fourth.nextState().data().get("heading")).isEqualTo("N");
        assertThat(fourth.done()).isTrue();
        assertThat(fourth.success()).isFalse();
        assertThat(fourth.endReason()).isEqualTo("LOOP");
        assertThat(fourth.nextState().ended()).isTrue();
        assertThat(run.steps().get(2).done()).isFalse();
        // red when the loop check is skipped in SCORED mode
    }

    @Test
    @DisplayName("T16 the same sequence in TRAINING (seed 0) does not end: no loop rule, one collision per bump")
    void training_sameSequence_doesNotEnd() {
        // training from the level start pose (seed 0)
        Play.Run run = Play.play(world, 1, RunMode.TRAINING, 0L, "FLFF");
        StepResult fourth = run.steps().get(3);

        assertThat(fourth.outcomes()).containsExactly("COLLISION", "STEP");
        assertThat(fourth.done()).isFalse();
        assertThat(fourth.endReason()).isNull();
        assertThat(run.counter("collisions")).isEqualTo(1);
        assertThat(run.ticks()).isEqualTo(4);
        // red when the loop check is applied in TRAINING mode
    }

    @Test
    @DisplayName("T17 level 1 SCORED R from the start leaves the grid: COLLISION, heading S, not done; then F ends with LOOP")
    void scored_sideMoveOutsideGrid_collidesAndKeepsNewHeading() {
        Play.Run run = Play.scored(world, 1, "RF");
        StepResult first = run.steps().get(0);

        assertThat(first.outcomes()).containsExactly("COLLISION", "STEP");
        assertThat(first.nextState().data().get("x")).isEqualTo(0);
        assertThat(first.nextState().data().get("y")).isEqualTo(4);
        assertThat(first.nextState().data().get("heading")).isEqualTo("S");
        assertThat(first.done()).isFalse();
        assertThat(run.steps().get(1).done()).isTrue();
        assertThat(run.steps().get(1).endReason()).isEqualTo("LOOP");
        // red when blocked() does not treat cells outside the grid as walls
    }

    @Test
    @DisplayName("T18 level 1 F,L,L,L: progress, regress and a revisit of the start cell (otherMistakes 1), not done in SCORED")
    void scored_revisitOfStartCell_countsOtherMistake() {
        Play.Run run = Play.scored(world, 1, "FLLL");

        assertThat(run.steps().get(0).outcomes()).containsExactly("PROGRESS", "STEP");
        assertThat(run.steps().get(1).outcomes()).containsExactly("PROGRESS", "STEP");
        assertThat(run.steps().get(2).outcomes()).containsExactly("REGRESS", "STEP");
        assertThat(run.steps().get(3).outcomes()).containsExactly("REVISIT", "REGRESS", "STEP");
        assertThat(run.steps().get(3).mistakeDelta()).isEqualTo(1);
        assertThat(run.counter("otherMistakes")).isEqualTo(1);
        assertThat(run.last().done()).isFalse();
        // red when the start cell is not put in visited (no REVISIT on the 4th step)
    }

    private static int rank(String outcome) {
        return switch (outcome) {
            case "GOAL", "COLLISION", "HAZARD", "REVISIT" -> 0;
            case "BONUS" -> 1;
            case "PROGRESS", "REGRESS" -> 2;
            case "STEP" -> 3;
            default -> throw new AssertionError("unknown outcome " + outcome);
        };
    }

    @Test
    @DisplayName("T19 outcomes keep the order GOAL/COLLISION/HAZARD/REVISIT, BONUS, PROGRESS/REGRESS, STEP on every step")
    void outcomes_keepContractOrder() {
        List<Play.Run> runs = new ArrayList<>();
        runs.add(Play.scored(world, 1, "FFFFFLFFF"));
        runs.add(Play.scored(world, 2, "FFLRFFFFLFFFF"));
        runs.add(Play.scored(world, 2, "FFLRFLFFFFRFF"));
        runs.add(Play.scored(world, 2, "FFFFFFFLFFFFF"));
        runs.add(Play.scored(world, 1, "FLFF"));
        runs.add(Play.scored(world, 1, "FLLL"));

        int collisionSteps = 0;
        for (Play.Run run : runs) {
            for (StepResult step : run.steps()) {
                List<String> outcomes = step.outcomes();
                for (int i = 1; i < outcomes.size(); i++) {
                    assertThat(rank(outcomes.get(i))).as("order in %s", outcomes).isGreaterThan(rank(outcomes.get(i - 1)));
                }
                assertThat(outcomes.get(outcomes.size() - 1)).isEqualTo("STEP");
                if (outcomes.contains("COLLISION") || outcomes.contains("GOAL")) {
                    assertThat(outcomes).as("no shaping after %s", outcomes).doesNotContain("PROGRESS", "REGRESS");
                }
                if (outcomes.contains("COLLISION")) {
                    collisionSteps++;
                }
            }
        }
        assertThat(collisionSteps).isGreaterThan(0);
        // red when STEP is appended first or shaping is added after a collision or the goal
    }

    @Test
    @DisplayName("T20 reward is the neutral sum: [COLLISION,STEP] -0.32, [REVISIT,REGRESS,STEP] -0.12, [GOAL,STEP] 0.98")
    void reward_isNeutralSum() {
        Play.Run collision = Play.scored(world, 1, "FLFF");
        Play.Run revisit = Play.scored(world, 1, "FLLL");
        Play.Run goal = Play.scored(world, 1, "FFFFFLFFF");

        assertThat(collision.last().outcomes()).containsExactly("COLLISION", "STEP");
        assertThat(collision.last().reward()).isCloseTo(-0.32, within(TOLERANCE));
        assertThat(revisit.last().outcomes()).containsExactly("REVISIT", "REGRESS", "STEP");
        assertThat(revisit.last().reward()).isCloseTo(-0.12, within(TOLERANCE));
        assertThat(goal.last().outcomes()).containsExactly("GOAL", "STEP");
        assertThat(goal.last().reward()).isCloseTo(0.98, within(TOLERANCE));
        // red when the step reward is computed with a strategy (collision multiplier 2 gives -0.62)
    }

    @Test
    @DisplayName("T21 level 1 TRAINING 30 x F: step 29 goes on, step 30 ends with TICK_LIMIT, 25 collisions")
    void training_tickLimit_endsOnTick30() {
        Play.Run run = Play.play(world, 1, RunMode.TRAINING, 0L, "F".repeat(30));

        assertThat(run.steps().get(28).done()).isFalse();
        assertThat(run.steps().get(28).endReason()).isNull();
        assertThat(run.last().done()).isTrue();
        assertThat(run.last().success()).isFalse();
        assertThat(run.last().endReason()).isEqualTo("TICK_LIMIT");
        assertThat(run.ticks()).isEqualTo(30);
        assertThat(run.counter("collisions")).isEqualTo(25);
        // red when the limit test is `tick > tickLimit` (the run would end one step late)
    }

    @Test
    @DisplayName("T22 step on an ended state or with an unknown action throws; availableActions lists 3 keys, none when ended")
    void step_rejectsEndedStateAndUnknownAction_availableActions() {
        EnvironmentState start = world.initialState(1001L, 1, RunMode.SCORED);
        EnvironmentState ended = Play.scored(world, 1, "FFFFFLFFF").last().nextState();

        assertThatThrownBy(() -> world.step(ended, "MOVE_FORWARD")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> world.step(start, "JUMP")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> world.step(start, null)).isInstanceOf(IllegalArgumentException.class);
        assertThat(world.availableActions(start)).containsExactly("MOVE_FORWARD", "MOVE_LEFT", "MOVE_RIGHT");
        assertThat(world.availableActions(ended)).isEmpty();
        // red when the ended-state check is removed (the step would be applied)
    }

    @Test
    @DisplayName("T23 step leaves its input equal, returns unmodifiable data and gives equal results for equal calls")
    void step_isPure() {
        EnvironmentState start = world.initialState(2002L, 2, RunMode.SCORED);
        EnvironmentState copyOfStart = new EnvironmentState(start.tick(), start.ended(), new java.util.LinkedHashMap<>(start.data()));

        StepResult first = world.step(start, "MOVE_FORWARD");
        StepResult second = world.step(start, "MOVE_FORWARD");

        assertThat(start).isEqualTo(copyOfStart);
        assertThat(first).isEqualTo(second);
        assertThatThrownBy(() -> first.nextState().data().put("x", 9)).isInstanceOf(UnsupportedOperationException.class);
        List<Object> visited = (List<Object>) first.nextState().data().get("visited");
        assertThatThrownBy(() -> visited.add(1)).isInstanceOf(UnsupportedOperationException.class);
        List<Object> seen = (List<Object>) first.nextState().data().get("seen");
        assertThatThrownBy(() -> seen.add(1)).isInstanceOf(UnsupportedOperationException.class);
        assertThat((List<?>) start.data().get("collectedBonusIds")).isEmpty();
        // red when toData returns a mutable shared list (a mutation would leak into the next call)
    }

    @Test
    @DisplayName("T63 step and observe reject state data with a missing key, a wrong type or an unknown heading")
    void malformedStateData_isRejected() {
        EnvironmentState valid = world.initialState(1001L, 1, RunMode.SCORED);
        List<Map<String, Object>> broken = new ArrayList<>();
        Map<String, Object> missing = new LinkedHashMap<>(valid.data());
        missing.remove("collisions");
        broken.add(missing);
        Map<String, Object> wrongType = new LinkedHashMap<>(valid.data());
        wrongType.put("x", "left");
        broken.add(wrongType);
        Map<String, Object> unknownHeading = new LinkedHashMap<>(valid.data());
        unknownHeading.put("heading", "X");
        broken.add(unknownHeading);
        Map<String, Object> noHeading = new LinkedHashMap<>(valid.data());
        noHeading.put("heading", null);
        broken.add(noHeading);
        broken.add(new LinkedHashMap<>());

        for (Map<String, Object> data : broken) {
            EnvironmentState state = new EnvironmentState(0, false, data);
            assertThatThrownBy(() -> world.step(state, "MOVE_FORWARD")).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> world.observe(state)).isInstanceOf(IllegalArgumentException.class);
        }
        // red when fromData lets a missing key surface as a NullPointerException instead of IllegalArgumentException
    }
}
