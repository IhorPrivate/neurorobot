package ua.nure.neurorobot.worlds.sdk;

/**
 * One thing that can happen in a step.
 *
 * @param key      outcome key reported by {@link StepResult#outcomes()}
 * @param category mistake class and strategy multiplier that apply
 * @param reward   training reward before strategy multipliers
 */
public record OutcomeRule(String key, OutcomeCategory category, double reward) {}
