package ua.nure.neurorobot.worlds.sdk;

/** Facts of a finished scored run, the only input of scoring. */
public record ScoredRun(
        boolean success, int ticks, int collisions, int dangerousDecisions, int otherMistakes, long seed, int stage) {}
