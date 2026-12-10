package ua.nure.neurorobot.simulation;

import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.worlds.sdk.ScoredRun;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;

/**
 * Skeleton stand-in for {@link SimulationRunner} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/10-attempts} deletes this class in the commit that adds the real implementation.
 */
public class StubSimulationRunner implements SimulationRunner {

    @Override
    public SimulationState start(WorldAdapter world, long seed, int stage) {
        throw new UnsupportedOperationException("SimulationRunner.start is not implemented yet (feature/10-attempts)");
    }

    @Override
    public SimulationStep advance(WorldAdapter world, ModelSnapshot model, SimulationState state) {
        throw new UnsupportedOperationException("SimulationRunner.advance is not implemented yet (feature/10-attempts)");
    }

    @Override
    public ScoredRun toScoredRun(SimulationState finalState, boolean success, long seed, int stage) {
        throw new UnsupportedOperationException("SimulationRunner.toScoredRun is not implemented yet (feature/10-attempts)");
    }
}
