package ua.nure.neurorobot.attempts.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ua.nure.neurorobot.ai.ModelInference;
import ua.nure.neurorobot.simulation.GreedySimulationRunner;
import ua.nure.neurorobot.simulation.SimulationRunner;

/** Beans of the module {@code attempts}: the simulation runner and the ticker settings. */
@Configuration
@EnableConfigurationProperties(AttemptsProperties.class)
public class AttemptsConfig {

    /**
     * The greedy runner of scored attempts; it holds no state besides the inference bean of {@code models}.
     *
     * @param inference the {@link ModelInference} bean registered by the module {@code models}
     * @return the runner
     */
    @Bean
    SimulationRunner simulationRunner(ModelInference inference) {
        return new GreedySimulationRunner(inference);
    }
}
