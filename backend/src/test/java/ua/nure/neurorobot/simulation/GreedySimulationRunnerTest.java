package ua.nure.neurorobot.simulation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.ai.DenseNetwork;
import ua.nure.neurorobot.ai.ModelInference;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.ai.ParameterTensor;
import ua.nure.neurorobot.worlds.robotics.RoboticsWorld;
import ua.nure.neurorobot.worlds.sdk.EnvironmentState;
import ua.nure.neurorobot.worlds.sdk.RunMode;
import ua.nure.neurorobot.worlds.sdk.ScoreResult;
import ua.nure.neurorobot.worlds.sdk.ScoredRun;

/** Rows T01-T10: the scored tick, played with the real robotics world and the real dense network. */
class GreedySimulationRunnerTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final RoboticsWorld world = new RoboticsWorld();
    private final GreedySimulationRunner runner = new GreedySimulationRunner(new DenseNetwork());

    private long seedOf(int stage) {
        return world.createChallengeSeed(42L, stage, 1);
    }

    /** Plays the model to the end of the run, the way the ticker does: every tick starts from the previous state. */
    private List<SimulationStep> play(ModelSnapshot model, int stage) {
        SimulationState state = runner.start(world, seedOf(stage), stage);
        List<SimulationStep> steps = new ArrayList<>();
        while (!state.environment().ended()) {
            SimulationStep step = runner.advance(world, model, state);
            steps.add(step);
            state = step.after();
        }
        return steps;
    }

    private static SimulationStep last(List<SimulationStep> steps) {
        return steps.get(steps.size() - 1);
    }

    private ScoreResult score(List<SimulationStep> steps, int stage) {
        SimulationStep end = last(steps);
        return world.score(runner.toScoredRun(end.after(), end.success(), seedOf(stage), stage));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> roundTrip(Map<String, Object> data) {
        return (Map<String, Object>) JSON.readValue(JSON.writeValueAsString(data), Map.class);
    }

    private static void assertBitwiseEqual(List<SimulationStep> actual, List<SimulationStep> expected) {
        assertThat(actual).hasSameSizeAs(expected);
        for (int i = 0; i < expected.size(); i++) {
            SimulationStep a = actual.get(i);
            SimulationStep e = expected.get(i);
            assertThat(a.stepNo()).as("step %d number", i + 1).isEqualTo(e.stepNo());
            assertThat(a.action()).as("step %d action", i + 1).isEqualTo(e.action());
            assertThat(bits(a.observation())).as("step %d observation", i + 1).containsExactly(bits(e.observation()));
            assertThat(bits(a.qValues())).as("step %d Q-values", i + 1).containsExactly(bits(e.qValues()));
            assertThat(Double.doubleToLongBits(a.reward())).as("step %d reward", i + 1)
                    .isEqualTo(Double.doubleToLongBits(e.reward()));
            assertThat(Double.doubleToLongBits(a.after().rewardSum())).as("step %d reward sum", i + 1)
                    .isEqualTo(Double.doubleToLongBits(e.after().rewardSum()));
            assertThat(a.outcomes()).as("step %d outcomes", i + 1).isEqualTo(e.outcomes());
            assertThat(a.after().environment().data()).as("step %d state data", i + 1)
                    .isEqualTo(e.after().environment().data());
            assertThat(a.after().environment().tick()).isEqualTo(e.after().environment().tick());
            assertThat(a.done()).isEqualTo(e.done());
            assertThat(a.endReason()).isEqualTo(e.endReason());
        }
    }

    private static Long[] bits(double[] values) {
        Long[] bits = new Long[values.length];
        for (int i = 0; i < values.length; i++) {
            bits[i] = Double.doubleToLongBits(values[i]);
        }
        return bits;
    }

    @Test
    @DisplayName("T01 REF on level 1 needs 9 steps, the last is GOAL, no mistake, score 100 / 100 / 100")
    void play_refModelLevel1_reachesGoalInNineSteps() {
        // red when the observation is selected in manifest order instead of the model's keys (the choices change)
        List<SimulationStep> steps = play(ReferenceModels.ref().snapshot(), 1);

        assertThat(steps).hasSize(9);
        SimulationStep end = last(steps);
        assertThat(end.done()).isTrue();
        assertThat(end.success()).isTrue();
        assertThat(end.endReason()).isEqualTo("GOAL");
        assertThat(end.outcomes()).contains("GOAL");
        assertThat(end.after().collisions() + end.after().dangerousDecisions() + end.after().otherMistakes()).isZero();
        assertThat(steps.subList(0, 8)).allMatch(step -> !step.done());
        ScoreResult score = score(steps, 1);
        assertThat(score.success()).isTrue();
        assertThat(score.quality()).isEqualByComparingTo("100.000");
        assertThat(score.speed()).isEqualByComparingTo("100.000");
        assertThat(score.combined()).isEqualByComparingTo("100.000");
    }

    @Test
    @DisplayName("T02 REF on level 2 needs 13 steps with 2 dangerous decisions: quality 88, speed 100, combined 94")
    void play_refModelLevel2_countsTwoHazardsAsDangerousDecisions() {
        // red when a DANGER outcome is counted as a collision
        List<SimulationStep> steps = play(ReferenceModels.ref().snapshot(), 2);

        assertThat(steps).hasSize(13);
        SimulationState end = last(steps).after();
        assertThat(end.dangerousDecisions()).isEqualTo(2);
        assertThat(end.collisions()).isZero();
        assertThat(end.otherMistakes()).isZero();
        ScoreResult score = score(steps, 2);
        assertThat(score.quality()).isEqualByComparingTo("88.000");
        assertThat(score.speed()).isEqualByComparingTo("100.000");
        assertThat(score.combined()).isEqualByComparingTo("94.000");
    }

    @Test
    @DisplayName("T03 TURN on level 2 needs 15 ticks with 2 collisions counted across ticks: combined 81.333")
    void play_turnModelLevel2_carriesCountersFromTheState() {
        // red when the counters restart from 0 on each advance (only the last collision would count)
        List<SimulationStep> steps = play(ReferenceModels.turn().snapshot(), 2);

        assertThat(steps).hasSize(15);
        assertThat(steps.get(3).after().collisions()).isEqualTo(1);
        assertThat(steps.get(7).after().collisions()).isEqualTo(2);
        assertThat(last(steps).after().collisions()).isEqualTo(2);
        assertThat(last(steps).after().environment().tick()).isEqualTo(15);
        assertThat(score(steps, 2).combined()).isEqualByComparingTo("81.333");
    }

    @Test
    @DisplayName("T04 FWD on level 1 ends in a LOOP at step 6 with a collision, not a success")
    void play_fwdModelLevel1_endsInLoopAfterSixSteps() {
        // red when the runner overrides done with tick < tickLimit (the run would not end at step 6)
        List<SimulationStep> steps = play(ReferenceModels.fwd().snapshot(), 1);

        assertThat(steps).hasSize(6);
        assertThat(steps.subList(0, 5)).allMatch(step -> !step.done());
        SimulationStep end = last(steps);
        assertThat(end.stepNo()).isEqualTo(6);
        assertThat(end.outcomes()).contains("COLLISION");
        assertThat(end.endReason()).isEqualTo("LOOP");
        assertThat(end.done()).isTrue();
        assertThat(end.success()).isFalse();
        assertThat(end.after().collisions()).isEqualTo(1);
    }

    @Test
    @DisplayName("T05 two runs of the same world, model and seed are bitwise equal, also when repeated in one JVM")
    void play_sameInputsTwice_isBitwiseEqual() {
        // red when a tie between equal Q-values is broken by a new Random()
        for (var built : List.of(ReferenceModels.ref(), ReferenceModels.turn(), ReferenceModels.both(), ReferenceModels.fwd())) {
            ModelSnapshot model = built.snapshot();
            int stage = 2;
            List<SimulationStep> first = play(model, stage);
            List<SimulationStep> second = play(model, stage);
            List<SimulationStep> third = play(model, stage);
            assertBitwiseEqual(second, first);
            assertBitwiseEqual(third, first);
        }
        // a model whose Q-values all tie: the choice must still be the same every time
        ModelSnapshot flat = ReferenceModels.fwd().snapshot();
        ModelSnapshot allTied = new ModelSnapshot(flat.id(), 1, null, flat.architecture(),
                new ModelParameters(1, flat.parameters().weights(), List.of(new double[] {0.0, 0.0, 0.0})), flat.sha256());
        assertBitwiseEqual(play(allTied, 1), play(allTied, 1));
    }

    @Test
    @DisplayName("T06 a run whose state is JSON round-tripped between every tick is bitwise equal to the plain run")
    void play_withStateReloadedBetweenTicks_isBitwiseEqualToThePlainRun() {
        // red when the runner keeps the last state in a field and ignores the state argument
        for (var built : List.of(ReferenceModels.ref(), ReferenceModels.turn(), ReferenceModels.both())) {
            ModelSnapshot model = built.snapshot();
            List<SimulationStep> plain = play(model, 2);

            SimulationState state = runner.start(world, seedOf(2), 2);
            List<SimulationStep> reloaded = new ArrayList<>();
            while (!state.environment().ended()) {
                SimulationStep step = runner.advance(world, model, state);
                reloaded.add(step);
                SimulationState after = step.after();
                EnvironmentState env = after.environment();
                state = new SimulationState(new EnvironmentState(env.tick(), env.ended(), roundTrip(env.data())),
                        after.stepNo(), after.collisions(), after.dangerousDecisions(), after.otherMistakes(),
                        after.bonusesCollected(), after.rewardSum());
            }
            assertBitwiseEqual(reloaded, plain);
        }
    }

    @Test
    @DisplayName("T07 a model with the 6 keys in its own order records the observation selected by those keys")
    void advance_modelWithReorderedKeys_recordsObservationInModelKeyOrder() {
        // red when the step records obs.featureValues() (manifest order) instead of the model's key order
        ReferenceModels.Built both = ReferenceModels.both();
        List<String> keys = new ArrayList<>(both.architecture().observationKeys());
        List<String> reversed = new ArrayList<>(keys);
        java.util.Collections.reverse(reversed);
        double[] flat = both.parameters().weights().get(0).values();
        double[] mirrored = new double[flat.length];
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < keys.size(); col++) {
                mirrored[row * keys.size() + (keys.size() - 1 - col)] = flat[row * keys.size() + col];
            }
        }
        ModelSnapshot model = new ModelSnapshot(java.util.UUID.randomUUID(), 1, null,
                new ua.nure.neurorobot.ai.ModelArchitecture(1, reversed, ReferenceModels.ACTIONS,
                        both.architecture().layers()),
                new ModelParameters(1, List.of(new ParameterTensor(3, keys.size(), mirrored)),
                        both.parameters().biases()),
                "0".repeat(64));

        SimulationState state = runner.start(world, seedOf(2), 2);
        int steps = 0;
        while (!state.environment().ended()) {
            double[] expected = world.observe(state.environment()).select(reversed);
            SimulationStep step = runner.advance(world, model, state);
            assertThat(bits(step.observation())).as("step %d", step.stepNo()).containsExactly(bits(expected));
            state = step.after();
            steps++;
        }
        assertThat(steps).isEqualTo(13);
        assertThat(state.bonusesCollected()).isEqualTo(1);
    }

    @Test
    @DisplayName("T08 start gives step 0, zero counters and the scored initial state; advance on an ended state throws")
    void start_andAdvanceOnEndedState_followTheContract() {
        // red when start uses RunMode.TRAINING (the initial state differs from the SCORED one)
        SimulationState start = runner.start(world, seedOf(1), 1);

        assertThat(start.stepNo()).isZero();
        assertThat(start.collisions()).isZero();
        assertThat(start.dangerousDecisions()).isZero();
        assertThat(start.otherMistakes()).isZero();
        assertThat(start.bonusesCollected()).isZero();
        assertThat(start.rewardSum()).isZero();
        assertThat(start.environment()).isEqualTo(world.initialState(seedOf(1), 1, RunMode.SCORED));
        assertThat(start.environment().data().get("mode")).isEqualTo("SCORED");

        List<SimulationStep> steps = play(ReferenceModels.ref().snapshot(), 1);
        SimulationState ended = last(steps).after();
        ModelSnapshot model = ReferenceModels.ref().snapshot();
        assertThatThrownBy(() -> runner.advance(world, model, ended)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> runner.advance(world, model, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new GreedySimulationRunner(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    @DisplayName("T09 BOTH on level 2 collects b2 once; the scored-run facts carry the environment tick, counters, seed and stage")
    void toScoredRun_bothModelLevel2_carriesTheFactsOfTheFinalState() {
        // red when the ticks are taken as stepNo - 1 instead of the environment tick
        List<SimulationStep> steps = play(ReferenceModels.both().snapshot(), 2);
        SimulationState end = last(steps).after();

        assertThat(end.bonusesCollected()).isEqualTo(1);
        assertThat(world.collectedRewardIds(end.environment())).containsExactly("b2");
        assertThat(runner.toScoredRun(end, true, 2002L, 2)).isEqualTo(new ScoredRun(true, 13, 0, 0, 0, 2002L, 2));

        SimulationState refEnd = last(play(ReferenceModels.ref().snapshot(), 2)).after();
        assertThat(runner.toScoredRun(refEnd, true, 2002L, 2)).isEqualTo(new ScoredRun(true, 13, 0, 2, 0, 2002L, 2));
        assertThat(runner.toScoredRun(refEnd, false, 7L, 1)).isEqualTo(new ScoredRun(false, 13, 0, 2, 0, 7L, 1));
        assertThat(world.score(runner.toScoredRun(end, true, 2002L, 2)).combined()).isEqualByComparingTo(new BigDecimal("100"));
    }

    @Test
    @DisplayName("T10 the returned observation and Q-value arrays are copies and the input state is unchanged")
    void advance_returnsCopiesAndLeavesTheInputStateAlone() {
        // red when the step returns the inference's own Q array (or the feature array it passed in)
        double[] q = {0.9, 0.1, 0.2};
        List<double[]> seenFeatures = new ArrayList<>();
        ModelInference inference = new ModelInference() {
            @Override
            public double[] predictQ(ModelSnapshot model, double[] features) {
                seenFeatures.add(features);
                return q;
            }

            @Override
            public int chooseAction(double[] qValues, List<String> actionKeys, List<String> availableActions) {
                return new DenseNetwork().chooseAction(qValues, actionKeys, availableActions);
            }

            @Override
            public ua.nure.neurorobot.ai.DecisionTrace trace(ModelSnapshot model, double[] features) {
                throw new UnsupportedOperationException();
            }
        };
        GreedySimulationRunner stubbed = new GreedySimulationRunner(inference);
        SimulationState state = stubbed.start(world, seedOf(1), 1);
        Map<String, Object> dataBefore = new LinkedHashMap<>(state.environment().data());

        SimulationStep step = stubbed.advance(world, ReferenceModels.ref().snapshot(), state);

        assertThat(step.qValues()).isNotSameAs(q).containsExactly(0.9, 0.1, 0.2);
        assertThat(step.observation()).isNotSameAs(seenFeatures.get(0)).containsExactly(seenFeatures.get(0));
        assertThat(state.environment().data()).isEqualTo(dataBefore);
        assertThat(state.environment().tick()).isZero();
        assertThat(state.stepNo()).isZero();
        assertThat(step.after().stepNo()).isEqualTo(1);
        assertThat(step.after()).isNotSameAs(state);
    }

    @Test
    @DisplayName("BT-9 LEFT on level 1 ends in a LOOP at step 6: the REVISIT outcomes of steps 3 and 6 count as other mistakes, apart from the collision")
    void play_leftModelLevel1_countsRevisitsAsOtherMistakes() {
        // red when the OTHER_MISTAKE arm counts into another counter or is dropped (otherMistakes is not 2)
        List<SimulationStep> steps = play(ReferenceModels.left().snapshot(), 1);

        assertThat(steps).hasSize(6);
        assertThat(steps.get(1).outcomes()).contains("COLLISION");
        assertThat(steps.get(2).outcomes()).contains("REVISIT");
        assertThat(steps.get(2).after().otherMistakes()).isEqualTo(1);
        assertThat(steps.get(5).outcomes()).contains("REVISIT");
        SimulationState end = last(steps).after();
        assertThat(end.otherMistakes()).isEqualTo(2);
        assertThat(end.collisions()).isEqualTo(1);
        assertThat(end.dangerousDecisions()).isZero();
        assertThat(end.bonusesCollected()).isZero();
        assertThat(last(steps).endReason()).isEqualTo("LOOP");
        assertThat(runner.toScoredRun(end, false, seedOf(1), 1)).isEqualTo(new ScoredRun(false, 6, 1, 0, 2, seedOf(1), 1));
    }
}
