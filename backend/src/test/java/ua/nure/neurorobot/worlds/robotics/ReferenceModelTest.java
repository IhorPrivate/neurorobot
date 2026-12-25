package ua.nure.neurorobot.worlds.robotics;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.worlds.sdk.EnvironmentState;
import ua.nure.neurorobot.worlds.sdk.Observation;
import ua.nure.neurorobot.worlds.sdk.RunMode;
import ua.nure.neurorobot.worlds.sdk.ScoreResult;
import ua.nure.neurorobot.worlds.sdk.StepResult;

/**
 * The reference models of contract section 10, played greedily in a SCORED run. The linear Q function is local to
 * this test (no import of the ai module); ties go to the first action.
 */
class ReferenceModelTest {

    private static final List<String> ACTIONS = List.of("MOVE_FORWARD", "MOVE_LEFT", "MOVE_RIGHT");
    private static final List<String> BASE = List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right");

    private final RoboticsWorld world = new RoboticsWorld();

    /** Linear Q: one weight row and one bias per action; the rows follow the order of {@code keys}. */
    private record LinearModel(List<String> keys, double[][] weights, double[] biases) {

        String choose(Observation observation) {
            double[] x = observation.select(keys);
            int best = 0;
            double bestValue = Double.NEGATIVE_INFINITY;
            for (int a = 0; a < ACTIONS.size(); a++) {
                double q = biases[a];
                for (int i = 0; i < x.length; i++) {
                    q += weights[a][i] * x[i];
                }
                if (q > bestValue) {
                    bestValue = q;
                    best = a;
                }
            }
            return ACTIONS.get(best);
        }
    }

    /** The reference direct model; the sensor columns are added when the keys list names them. */
    private static LinearModel direct(double turn, boolean hazardSensor, boolean bonusSensor) {
        List<String> keys = new ArrayList<>(BASE);
        if (hazardSensor) {
            keys.add("hazard_ahead");
        }
        if (bonusSensor) {
            keys.add("bonus_side");
        }
        double[][] w = new double[3][keys.size()];
        w[0][0] = -1.0;
        w[0][1] = 0.5;
        w[1][2] = turn;
        w[2][3] = turn;
        if (hazardSensor) {
            w[0][4] = -1.0;
        }
        if (bonusSensor) {
            w[1][keys.indexOf("bonus_side")] = -0.6;
            w[2][keys.indexOf("bonus_side")] = 0.6;
        }
        return new LinearModel(List.copyOf(keys), w, new double[] {0.0, 0.05, 0.0});
    }

    private Play.Run run(LinearModel model, int stage) {
        EnvironmentState state = world.initialState(Play.challengeSeed(stage), stage, RunMode.SCORED);
        List<StepResult> steps = new ArrayList<>();
        int limit = world.manifest().levels().get(stage - 1).tickLimit();
        while (!state.ended() && steps.size() <= limit) {
            StepResult result = world.step(state, model.choose(world.observe(state)));
            steps.add(result);
            state = result.nextState();
        }
        return new Play.Run(world.initialState(Play.challengeSeed(stage), stage, RunMode.SCORED), steps);
    }

    @Test
    @DisplayName("T12 the direct reference model needs 9 ticks on level 1 (100.000) and 13 ticks with 2 hazards on level 2 (94.000)")
    void directModel_matchesReferenceTable() {
        LinearModel model = direct(0.3, false, false);

        Play.Run one = run(model, 1);
        assertThat(one.last().success()).isTrue();
        assertThat(one.ticks()).isEqualTo(9);
        Play.assertScore(world.score(Play.scoredRun(1, one)), "100.000", "100.000", "100.000");

        Play.Run two = run(model, 2);
        assertThat(two.last().success()).isTrue();
        assertThat(two.ticks()).isEqualTo(13);
        assertThat(two.counter("dangerousDecisions")).isEqualTo(2);
        assertThat(two.counter("collisions")).isEqualTo(0);
        Play.assertScore(world.score(Play.scoredRun(2, two)), "88.000", "100.000", "94.000");
        // red when Sensors swaps goal_left and goal_right (the model turns away from the goal)
    }

    @Test
    @DisplayName("T13 the turning model (goal_left, goal_right weights 0.7): level 1 9 ticks 100.000; level 2 15 ticks, 2 collisions, 81.333")
    void turningModel_matchesReferenceTable() {
        LinearModel model = direct(0.7, false, false);

        Play.Run one = run(model, 1);
        assertThat(one.ticks()).isEqualTo(9);
        Play.assertScore(world.score(Play.scoredRun(1, one)), "100.000", "100.000", "100.000");

        Play.Run two = run(model, 2);
        assertThat(two.last().success()).isTrue();
        assertThat(two.ticks()).isEqualTo(15);
        assertThat(two.counter("collisions")).isEqualTo(2);
        assertThat(two.counter("dangerousDecisions")).isEqualTo(0);
        assertThat(two.counter("otherMistakes")).isEqualTo(0);
        Play.assertScore(world.score(Play.scoredRun(2, two)), "76.000", "86.667", "81.333");
        // red when a blocked side move keeps the old heading (the robot would never turn)
    }

    @Test
    @DisplayName("T14 with the hazard sensor level 2 takes 13 ticks, no mistake, 100.000; with both sensors it also collects b2")
    void sensorModels_matchReferenceTable() {
        Play.Run hazard = run(direct(0.3, true, false), 2);
        assertThat(hazard.last().success()).isTrue();
        assertThat(hazard.ticks()).isEqualTo(13);
        assertThat(hazard.counter("collisions") + hazard.counter("dangerousDecisions") + hazard.counter("otherMistakes"))
                .isEqualTo(0);
        Play.assertScore(world.score(Play.scoredRun(2, hazard)), "100.000", "100.000", "100.000");

        Play.Run both = run(direct(0.3, true, true), 2);
        assertThat(both.last().success()).isTrue();
        assertThat(both.ticks()).isEqualTo(13);
        assertThat(both.counter("collisions") + both.counter("dangerousDecisions") + both.counter("otherMistakes"))
                .isEqualTo(0);
        assertThat(world.collectedRewardIds(both.last().nextState())).containsExactly("b2");
        Play.assertScore(world.score(Play.scoredRun(2, both)), "100.000", "100.000", "100.000");
        // red when bonus_side has its sign inverted (b2 is not collected, or the route gets longer)
    }

    @Test
    @DisplayName("W08 the direct model loops on level 3 (13 ticks) and level 4 (6 ticks) and reaches the finish on level 5 in 18 ticks")
    void directModel_matchesReferenceTableOfTheNewLevels() {
        List<LinearModel> models = List.of(direct(0.3, false, false), direct(0.3, true, false), direct(0.3, true, true));
        for (int i = 0; i < models.size(); i++) {
            int inputs = 4 + i;

            Play.Run three = run(models.get(i), 3);
            assertThat(three.last().endReason()).as("level 3, %d inputs", inputs).isEqualTo("LOOP");
            assertThat(three.ticks()).as("level 3, %d inputs", inputs).isEqualTo(13);

            Play.Run four = run(models.get(i), 4);
            assertThat(four.last().endReason()).as("level 4, %d inputs", inputs).isEqualTo("LOOP");
            assertThat(four.ticks()).as("level 4, %d inputs", inputs).isEqualTo(6);

            Play.Run five = run(models.get(i), 5);
            assertThat(five.last().success()).as("level 5, %d inputs", inputs).isTrue();
            assertThat(five.ticks()).as("level 5, %d inputs", inputs).isEqualTo(18);
            assertThat(five.counter("collisions") + five.counter("otherMistakes")).isEqualTo(0);
            assertThat(five.counter("dangerousDecisions")).isEqualTo(inputs == 4 ? 1 : 0);
            assertThat(world.collectedRewardIds(five.last().nextState())).containsExactly("b2");
            Play.assertScore(world.score(Play.scoredRun(5, five)), inputs == 4 ? "94.000" : "100.000", "88.889",
                    inputs == 4 ? "91.444" : "94.444");
        }
        // red when score asks theoreticalMinTicks for stage - 1
    }
}
