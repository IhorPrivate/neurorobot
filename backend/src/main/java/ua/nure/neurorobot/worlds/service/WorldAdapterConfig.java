package ua.nure.neurorobot.worlds.service;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ua.nure.neurorobot.worlds.robotics.RoboticsWorld;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;

/** The world adapters shipped with the application; each is a bean and is installed at start-up. */
@Configuration
public class WorldAdapterConfig {

    /**
     * @return the robotics pilot world
     */
    @Bean
    WorldAdapter roboticsWorld() {
        return new RoboticsWorld();
    }
}
