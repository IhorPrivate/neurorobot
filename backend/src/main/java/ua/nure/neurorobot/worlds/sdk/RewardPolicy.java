package ua.nure.neurorobot.worlds.sdk;

import java.util.Collection;
import java.util.List;

/** The training reward table of a world. It never influences the rating. */
public record RewardPolicy(List<OutcomeRule> outcomes) {

    /** Category of an outcome key; NEUTRAL when the key is unknown. */
    public OutcomeCategory categoryOf(String outcomeKey) {
        for (OutcomeRule rule : outcomes) {
            if (rule.key().equals(outcomeKey)) {
                return rule.category();
            }
        }
        return OutcomeCategory.NEUTRAL;
    }

    /** Reward of one step under a strategy: sum of {@code rule.reward * profile.multiplier(rule.category)}. */
    public double reward(Collection<String> outcomeKeys, StrategyProfile profile) {
        double sum = 0.0;
        for (OutcomeRule rule : outcomes) {
            if (outcomeKeys.contains(rule.key())) {
                sum += rule.reward() * profile.multiplier(rule.category());
            }
        }
        return sum;
    }

    /** Reward of one step with every multiplier equal to 1 (used for the diagnostic reward of scored runs). */
    public double neutralReward(Collection<String> outcomeKeys) {
        double sum = 0.0;
        for (OutcomeRule rule : outcomes) {
            if (outcomeKeys.contains(rule.key())) {
                sum += rule.reward();
            }
        }
        return sum;
    }
}
