package ua.nure.neurorobot.attempts.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.ai.DecisionTrace;
import ua.nure.neurorobot.ai.DenseNetwork;
import ua.nure.neurorobot.ai.ModelInference;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.simulation.GreedySimulationRunner;
import ua.nure.neurorobot.simulation.ReferenceModels;
import ua.nure.neurorobot.simulation.SimulationRunner;
import ua.nure.neurorobot.simulation.SimulationState;
import ua.nure.neurorobot.worlds.robotics.RoboticsWorld;

/** Row T36: the runner bean is the greedy runner over the inference bean it is given. */
class AttemptsConfigTest {

    @Test
    @DisplayName("T36 simulationRunner returns a GreedySimulationRunner that calls the given inference")
    void simulationRunner_returnsAGreedyRunnerOverTheGivenInference() {
        // red when a stub runner is built (the type check or the call count fails)
        List<String> calls = new ArrayList<>();
        DenseNetwork real = new DenseNetwork();
        ModelInference spy = new ModelInference() {
            @Override
            public double[] predictQ(ModelSnapshot model, double[] features) {
                calls.add("predictQ");
                return real.predictQ(model, features);
            }

            @Override
            public int chooseAction(double[] qValues, List<String> actionKeys, List<String> availableActions) {
                calls.add("chooseAction");
                return real.chooseAction(qValues, actionKeys, availableActions);
            }

            @Override
            public DecisionTrace trace(ModelSnapshot model, double[] features) {
                return real.trace(model, features);
            }
        };

        SimulationRunner runner = new AttemptsConfig().simulationRunner(spy);

        assertThat(runner).isInstanceOf(GreedySimulationRunner.class);
        RoboticsWorld world = new RoboticsWorld();
        SimulationState start = runner.start(world, 1001L, 1);
        runner.advance(world, ReferenceModels.ref().snapshot(), start);
        assertThat(calls).containsExactly("predictQ", "chooseAction");
    }
}
