package ua.nure.neurorobot.simulation;

import java.util.List;
import java.util.Objects;
import ua.nure.neurorobot.ai.ModelInference;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.worlds.sdk.RunMode;
import ua.nure.neurorobot.worlds.sdk.ScoredRun;
import ua.nure.neurorobot.worlds.sdk.StepResult;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;

/**
 * The deterministic tick of a scored run: a frozen model chooses greedily in a world, one step per call.
 * The same model, seed and world give the same steps bit for bit. The runner holds no state between calls,
 * so a run can be continued from any persisted {@link SimulationState}.
 */
public final class GreedySimulationRunner implements SimulationRunner {

    private final ModelInference inference;

    /**
     * Creates a runner.
     *
     * @param inference forward pass and greedy choice of the model; not null
     */
    public GreedySimulationRunner(ModelInference inference) {
        this.inference = Objects.requireNonNull(inference, "inference");
    }

    /**
     * State before the first tick of a scored run.
     *
     * @param world the world to run in; not null
     * @param seed  challenge seed of the scored variant
     * @param stage 1-based stage number
     * @return the start state with zero counters
     */
    @Override
    public SimulationState start(WorldAdapter world, long seed, int stage) {
        Objects.requireNonNull(world, "world");
        return new SimulationState(world.initialState(seed, stage, RunMode.SCORED), 0, 0, 0, 0, 0, 0.0);
    }

    /**
     * Observes, lets the model choose greedily, applies the action. Pure: {@code state} is not modified.
     *
     * @param world the world to run in; not null
     * @param model the frozen model; not null
     * @param state progress before the tick; not null, its environment must not have ended
     * @return the executed tick
     * @throws IllegalStateException when the environment of {@code state} has ended
     */
    @Override
    public SimulationStep advance(WorldAdapter world, ModelSnapshot model, SimulationState state) {
        Objects.requireNonNull(world, "world");
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(state, "state");
        if (state.environment().ended()) {
            throw new IllegalStateException("The run has ended at tick " + state.environment().tick());
        }
        double[] features = world.observe(state.environment()).select(model.architecture().observationKeys());
        double[] q = inference.predictQ(model, features);
        List<String> actionKeys = model.architecture().actionKeys();
        int index = inference.chooseAction(q, actionKeys, world.availableActions(state.environment()));
        String action = actionKeys.get(index);
        StepResult result = world.step(state.environment(), action);

        int collisions = state.collisions();
        int dangerous = state.dangerousDecisions();
        int otherMistakes = state.otherMistakes();
        int bonuses = state.bonusesCollected();
        for (String key : result.outcomes()) {
            switch (world.manifest().rewardPolicy().categoryOf(key)) {
                case COLLISION -> collisions++;
                case DANGER -> dangerous++;
                case OTHER_MISTAKE -> otherMistakes++;
                case BONUS -> bonuses++;
                case NEUTRAL, GOAL -> { }
            }
        }
        SimulationState after = new SimulationState(result.nextState(), state.stepNo() + 1, collisions, dangerous,
                otherMistakes, bonuses, state.rewardSum() + result.reward());
        return new SimulationStep(after.stepNo(), features.clone(), action, q.clone(), result.reward(),
                result.outcomes(), result.mistakeDelta(), after, result.done(), result.success(), result.endReason());
    }

    /**
     * The facts of a finished run, ready for {@link WorldAdapter#score}.
     *
     * @param finalState progress after the last tick; not null
     * @param success    whether the goal was reached
     * @param seed       challenge seed of the run
     * @param stage      1-based stage number
     * @return the scored-run facts
     */
    @Override
    public ScoredRun toScoredRun(SimulationState finalState, boolean success, long seed, int stage) {
        Objects.requireNonNull(finalState, "finalState");
        return new ScoredRun(success, finalState.environment().tick(), finalState.collisions(),
                finalState.dangerousDecisions(), finalState.otherMistakes(), seed, stage);
    }
}
