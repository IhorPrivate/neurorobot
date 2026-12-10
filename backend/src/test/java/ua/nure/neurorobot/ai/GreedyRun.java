package ua.nure.neurorobot.ai;

import java.util.ArrayList;
import java.util.List;
import ua.nure.neurorobot.worlds.sdk.EnvironmentState;
import ua.nure.neurorobot.worlds.sdk.RunMode;
import ua.nure.neurorobot.worlds.sdk.StepResult;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;

/** A scored run of a model that always takes its best available action, as the engine runs it. */
final class GreedyRun {

    /** Result of one greedy run. */
    record Result(
            boolean success,
            int ticks,
            int collisions,
            int hazards,
            int revisits,
            List<String> actions,
            List<EnvironmentState> states) {}

    private GreedyRun() {}

    static Result run(WorldAdapter world, ModelSnapshot model, int stage) {
        DenseNetwork network = new DenseNetwork();
        EnvironmentState state = world.initialState(world.createChallengeSeed(0, stage, 1), stage, RunMode.SCORED);
        List<String> actions = new ArrayList<>();
        List<EnvironmentState> states = new ArrayList<>();
        states.add(state);
        int collisions = 0;
        int hazards = 0;
        int revisits = 0;
        boolean success = false;
        for (int guard = 0; guard < 1000 && !state.ended(); guard++) {
            double[] x = world.observe(state).select(model.architecture().observationKeys());
            double[] q = network.predictQ(model, x);
            int choice = network.chooseAction(q, model.architecture().actionKeys(), world.availableActions(state));
            String key = model.architecture().actionKeys().get(choice);
            StepResult res = world.step(state, key);
            actions.add(key);
            if (res.outcomes().contains("COLLISION")) {
                collisions++;
            }
            if (res.outcomes().contains("HAZARD")) {
                hazards++;
            }
            if (res.outcomes().contains("REVISIT")) {
                revisits++;
            }
            state = res.nextState();
            states.add(state);
            success = res.success();
        }
        return new Result(success, state.tick(), collisions, hazards, revisits, List.copyOf(actions), List.copyOf(states));
    }
}
