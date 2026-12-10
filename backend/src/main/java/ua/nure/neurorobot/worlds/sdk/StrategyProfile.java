package ua.nure.neurorobot.worlds.sdk;

/**
 * Parameters of one training strategy. A strategy changes training only; scoring ignores it.
 *
 * @param strategy             which strategy
 * @param title                display name
 * @param description          what really changes, in plain words
 * @param epsilonStart         exploration rate of the first episode, 0..1
 * @param epsilonEnd           exploration rate after the decay, 0..epsilonStart
 * @param epsilonDecayFraction share of the job's episodes over which epsilon falls linearly, 0..1
 * @param collisionMultiplier  factor applied to rewards of category COLLISION
 * @param dangerMultiplier     factor applied to rewards of category DANGER
 * @param bonusMultiplier      factor applied to rewards of category BONUS
 */
public record StrategyProfile(
        TrainingStrategy strategy,
        String title,
        String description,
        double epsilonStart,
        double epsilonEnd,
        double epsilonDecayFraction,
        double collisionMultiplier,
        double dangerMultiplier,
        double bonusMultiplier) {

    /** Factor this strategy applies to a reward of the given category; 1 for every other category. */
    public double multiplier(OutcomeCategory category) {
        return switch (category) {
            case COLLISION -> collisionMultiplier;
            case DANGER -> dangerMultiplier;
            case BONUS -> bonusMultiplier;
            case NEUTRAL, GOAL, OTHER_MISTAKE -> 1.0;
        };
    }

    /** Exploration rate for a 0-based episode index of a job with {@code totalEpisodes} episodes. */
    public double epsilonAt(int episodeIndex, int totalEpisodes) {
        double decayEpisodes = Math.max(1.0, epsilonDecayFraction * totalEpisodes);
        double progress = Math.min(1.0, episodeIndex / decayEpisodes);
        return epsilonStart + (epsilonEnd - epsilonStart) * progress;
    }
}
