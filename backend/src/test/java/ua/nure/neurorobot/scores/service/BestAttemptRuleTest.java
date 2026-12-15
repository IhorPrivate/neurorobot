package ua.nure.neurorobot.scores.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Rows T01 to T04: which of two attempts of one stage is the best (D2). */
class BestAttemptRuleTest {

    private static final Instant AT = Instant.parse("2026-12-14T10:00:00Z");

    private static StageBest best(int attemptNo, String quality, String combined, int ticks) {
        return new StageBest(1, UUID.randomUUID(), attemptNo, new BigDecimal(quality), new BigDecimal("50.000"),
                new BigDecimal(combined), ticks, AT);
    }

    @Test
    @DisplayName("T01 a higher combined score beats whatever the quality and the ticks are")
    void beats_higherCombined_winsRegardlessOfQualityAndTicks() {
        // red when quality is compared before combined: the challenger has the lower quality and the more ticks
        StageBest challenger = best(3, "10.000", "80.000", 400);
        StageBest holder = best(1, "100.000", "79.999", 1);

        assertThat(BestAttemptRule.beats(challenger, holder)).isTrue();
        assertThat(BestAttemptRule.beats(holder, challenger)).isFalse();
    }

    @Test
    @DisplayName("T02 equal combined: the higher quality beats, also with fewer ticks and an earlier attempt on the other side")
    void beats_equalCombined_higherQualityWins() {
        // red when the quality step is dropped: the challenger has more ticks and a later attempt, so ticks would decide
        StageBest challenger = best(3, "90.000", "80.0", 300);
        StageBest holder = best(1, "89.999", "80.000", 10);

        assertThat(BestAttemptRule.beats(challenger, holder)).isTrue();
        assertThat(BestAttemptRule.beats(holder, challenger)).isFalse();
    }

    @Test
    @DisplayName("T03 equal combined and quality: fewer ticks beats, also with a later attempt")
    void beats_equalCombinedAndQuality_fewerTicksWins() {
        // red when the comparison of ticks is turned round (more ticks would win)
        StageBest challenger = best(3, "90.000", "80.000", 20);
        StageBest holder = best(1, "90.000", "80.000", 21);

        assertThat(BestAttemptRule.beats(challenger, holder)).isTrue();
        assertThat(BestAttemptRule.beats(holder, challenger)).isFalse();
    }

    @Test
    @DisplayName("T04 equal in all keys: the lower attempt number beats; a later or the same attempt does not")
    void beats_allEqual_onlyTheEarlierAttemptBeats() {
        // red when the attempt number is compared with <= (the same attempt would beat itself)
        StageBest earlier = best(1, "90.000", "80.000", 20);
        StageBest later = best(2, "90.000", "80.000", 20);

        assertThat(BestAttemptRule.beats(earlier, later)).isTrue();
        assertThat(BestAttemptRule.beats(later, earlier)).isFalse();
        assertThat(BestAttemptRule.beats(earlier, earlier)).isFalse();
    }
}
