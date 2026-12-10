package ua.nure.neurorobot.simulation;

import java.util.List;

/**
 * One executed tick.
 *
 * @param stepNo       1-based step number
 * @param observation  input vector of the model before the action (the model's observation keys)
 * @param action       chosen action key
 * @param qValues      Q-values in action-key order
 * @param reward       neutral reward of the step
 * @param outcomes     outcome keys of the step
 * @param mistakeDelta mistakes added by the step
 * @param after        progress after the step
 * @param done         the run ended with this step
 * @param success      the goal was reached with this step
 * @param endReason    null, GOAL, LOOP or TICK_LIMIT
 */
public record SimulationStep(
        int stepNo,
        double[] observation,
        String action,
        double[] qValues,
        double reward,
        List<String> outcomes,
        int mistakeDelta,
        SimulationState after,
        boolean done,
        boolean success,
        String endReason) {}
