package ua.nure.neurorobot;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Entry point of the NeuroRobot backend, one modular monolith (docs/architecture.md). */
@SpringBootApplication
public class NeurorobotApplication {

    /**
     * Starts the application.
     *
     * @param args command line arguments, passed to Spring Boot
     */
    public static void main(String[] args) {
        SpringApplication.run(NeurorobotApplication.class, args);
    }
}
