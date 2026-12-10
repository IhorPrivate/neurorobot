package ua.nure.neurorobot.simulation;

import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.worlds.sdk.ScoredRun;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;

/** Runs a frozen model in a world, one tick at a time. Same model, seed and world: same steps, always. */
public interface SimulationRunner {

    /** State before the first tick of a scored run. */
    SimulationState start(WorldAdapter world, long seed, int stage);

    /** Observes, lets the model choose greedily, applies the action. Pure. */
    SimulationStep advance(WorldAdapter world, ModelSnapshot model, SimulationState state);

    /** The facts of a finished run, ready for {@link WorldAdapter#score}. */
    ScoredRun toScoredRun(SimulationState finalState, boolean success, long seed, int stage);
}
