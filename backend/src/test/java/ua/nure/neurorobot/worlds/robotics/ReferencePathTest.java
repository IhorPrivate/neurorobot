package ua.nure.neurorobot.worlds.robotics;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.worlds.sdk.StepResult;

/** The reference paths of the two maps, played through the public WorldAdapter port. */
class ReferencePathTest {

    private final RoboticsWorld world = new RoboticsWorld();

    private static void assertNoMistake(Play.Run run) {
        for (StepResult step : run.steps()) {
            assertThat(step.mistakeDelta()).isEqualTo(0);
            assertThat(step.outcomes()).doesNotContain("COLLISION", "HAZARD", "REVISIT");
        }
        assertThat(run.counter("collisions")).isEqualTo(0);
        assertThat(run.counter("dangerousDecisions")).isEqualTo(0);
        assertThat(run.counter("otherMistakes")).isEqualTo(0);
    }

    @Test
    @DisplayName("T08 level 1 SCORED path FFFFFLFFF reaches the goal on tick 9 without a mistake")
    void level1_referencePath_reachesGoalWithoutMistake() {
        Play.Run run = Play.scored(world, 1, "FFFFFLFFF");

        assertThat(run.ticks()).isEqualTo(9);
        assertThat(run.last().success()).isTrue();
        assertThat(run.last().done()).isTrue();
        assertThat(run.last().endReason()).isEqualTo("GOAL");
        assertThat(run.steps().subList(0, 8).stream().noneMatch(StepResult::done)).isTrue();
        assertNoMistake(run);
        // red when entering the goal cell does not end the run
    }

    @Test
    @DisplayName("T09 level 2 SCORED path FFLRFFFFLFFFF reaches the goal on tick 13 without a mistake")
    void level2_referencePath_reachesGoalWithoutMistake() {
        Play.Run run = Play.scored(world, 2, "FFLRFFFFLFFFF");

        assertThat(run.ticks()).isEqualTo(13);
        assertThat(run.last().success()).isTrue();
        assertThat(run.last().endReason()).isEqualTo("GOAL");
        assertNoMistake(run);
        // red when Heading.left() turns clockwise: the path would leave its cells
    }

    @Test
    @DisplayName("T10 level 2 path FFLRFLFFFFRFF collects bonus b2 on step 6 and reaches the goal on tick 13")
    void level2_bonusPath_collectsB2() {
        Play.Run run = Play.scored(world, 2, "FFLRFLFFFFRFF");

        assertThat(run.ticks()).isEqualTo(13);
        assertThat(run.last().endReason()).isEqualTo("GOAL");
        assertNoMistake(run);
        assertThat(run.steps().get(5).outcomes()).containsExactly("BONUS", "PROGRESS", "STEP");
        assertThat(world.collectedRewardIds(run.last().nextState())).containsExactly("b2");
        assertThat(world.collectedRewardIds(run.steps().get(4).nextState())).isEmpty();
        // red when a collected bonus is never added to collectedBonusIds
    }

    @Test
    @DisplayName("T11 level 2 path FFFFFFFLFFFFF crosses two hazards: 88.000 / 100.000 / 94.000")
    void level2_hazardPath_countsTwoDangerousDecisions() {
        Play.Run run = Play.scored(world, 2, "FFFFFFFLFFFFF");

        assertThat(run.ticks()).isEqualTo(13);
        assertThat(run.last().endReason()).isEqualTo("GOAL");
        assertThat(run.counter("dangerousDecisions")).isEqualTo(2);
        assertThat(run.counter("collisions")).isEqualTo(0);
        assertThat(run.counter("otherMistakes")).isEqualTo(0);
        assertThat(run.steps().get(2).outcomes()).contains("HAZARD");
        assertThat(run.steps().get(5).outcomes()).contains("HAZARD");
        assertThat(run.steps().get(2).mistakeDelta()).isEqualTo(1);
        assertThat(run.steps().get(5).mistakeDelta()).isEqualTo(1);
        Play.assertScore(world.score(Play.scoredRun(2, run)), "88.000", "100.000", "94.000");
        // red when a HAZARD outcome gives mistakeDelta 0 or is not counted
    }
}
