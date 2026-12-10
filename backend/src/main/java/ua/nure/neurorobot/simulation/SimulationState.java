package ua.nure.neurorobot.simulation;

import ua.nure.neurorobot.worlds.sdk.EnvironmentState;

/** Progress of a scored run between ticks; everything needed to continue after a pause or a restart. */
public record SimulationState(
        EnvironmentState environment,
        int stepNo,
        int collisions,
        int dangerousDecisions,
        int otherMistakes,
        int bonusesCollected,
        double rewardSum) {}
