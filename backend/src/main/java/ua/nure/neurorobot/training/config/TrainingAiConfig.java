package ua.nure.neurorobot.training.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ua.nure.neurorobot.ai.DqnTrainer;
import ua.nure.neurorobot.ai.LearningAlgorithm;

/** Registers the learning algorithm of {@code ai} and the properties of the training module. */
@Configuration
@EnableConfigurationProperties(TrainingProperties.class)
public class TrainingAiConfig {

    /**
     * The only learning algorithm of this version: DQN with a dense network.
     *
     * @return a new trainer; it keeps no state between calls
     */
    @Bean
    LearningAlgorithm learningAlgorithm() {
        return new DqnTrainer();
    }
}
