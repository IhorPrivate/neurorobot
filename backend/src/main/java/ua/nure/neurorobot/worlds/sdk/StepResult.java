package ua.nure.neurorobot.worlds.sdk;

import java.util.List;

/**
 * Result of one action.
 *
 * @param nextState    state after the action
 * @param outcomes     outcome keys that happened, each known to the manifest's reward policy
 * @param reward       neutral training reward of the step ({@link RewardPolicy#neutralReward})
 * @param mistakeDelta number of outcomes of category COLLISION, DANGER or OTHER_MISTAKE
 * @param success      true when the goal was reached by this step
 * @param done         true when the run ended by this step
 * @param endReason    null while running; otherwise GOAL, LOOP or TICK_LIMIT
 */
public record StepResult(
        EnvironmentState nextState,
        List<String> outcomes,
        double reward,
        int mistakeDelta,
        boolean success,
        boolean done,
        String endReason) {}
