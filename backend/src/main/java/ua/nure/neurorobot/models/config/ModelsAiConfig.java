package ua.nure.neurorobot.models.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ua.nure.neurorobot.ai.DenseModelFactory;
import ua.nure.neurorobot.ai.DenseModelValidator;
import ua.nure.neurorobot.ai.DenseNetwork;
import ua.nure.neurorobot.ai.ModelFactory;
import ua.nure.neurorobot.ai.ModelInference;
import ua.nure.neurorobot.ai.ModelValidator;

/** The only registration of the dense-network beans of {@code ai}; other modules inject them and register no second one. */
@Configuration
public class ModelsAiConfig {

    /** Deterministic factory of dense models. */
    @Bean
    ModelFactory modelFactory() {
        return new DenseModelFactory();
    }

    /** Shape, range, finiteness and hash checks. */
    @Bean
    ModelValidator modelValidator() {
        return new DenseModelValidator();
    }

    /** Forward pass and trace. */
    @Bean
    ModelInference modelInference() {
        return new DenseNetwork();
    }
}
