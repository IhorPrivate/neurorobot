package ua.nure.neurorobot.scores.service;

import java.util.Objects;

/** Decides which of two attempts of one stage is the better one. */
final class BestAttemptRule {

    private BestAttemptRule() {
    }

    /**
     * Tells whether the challenger is strictly better than the holder: higher combined score wins; on equal
     * combined, higher quality; then fewer simulated ticks; then the lower attempt number. Equal in all four
     * means the holder stays.
     *
     * @param challenger the new attempt
     * @param holder     the attempt that holds the best now
     * @return true when the challenger replaces the holder
     * @throws NullPointerException when an argument or a compared value is null
     */
    static boolean beats(StageBest challenger, StageBest holder) {
        Objects.requireNonNull(challenger, "challenger");
        Objects.requireNonNull(holder, "holder");
        int byCombined = challenger.combined().compareTo(holder.combined());
        if (byCombined != 0) {
            return byCombined > 0;
        }
        int byQuality = challenger.quality().compareTo(holder.quality());
        if (byQuality != 0) {
            return byQuality > 0;
        }
        if (challenger.simulatedTicks() != holder.simulatedTicks()) {
            return challenger.simulatedTicks() < holder.simulatedTicks();
        }
        return challenger.attemptNo() < holder.attemptNo();
    }
}
