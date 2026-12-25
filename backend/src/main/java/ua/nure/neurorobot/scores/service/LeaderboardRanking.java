package ua.nure.neurorobot.scores.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * Means of a pupil and the ranking of the overall, quality and speed tables. All tie-break keys are in the
 * private comparators of this class, so the order is changed in one place.
 */
final class LeaderboardRanking {

    private static final BigDecimal ZERO = new BigDecimal("0.000");

    private LeaderboardRanking() {
    }

    /**
     * Mean combined score over the levels run; a stage without a best counts 0.000.
     *
     * @param c the pupil
     * @return the mean, scale 3
     */
    static BigDecimal overall(Contender c) {
        return mean(c, StageBest::combined);
    }

    /**
     * Mean quality over the levels run; a stage without a best counts 0.000.
     *
     * @param c the pupil
     * @return the mean, scale 3
     */
    static BigDecimal quality(Contender c) {
        return mean(c, StageBest::quality);
    }

    /**
     * Mean speed over the levels run; a stage without a best counts 0.000.
     *
     * @param c the pupil
     * @return the mean, scale 3
     */
    static BigDecimal speed(Contender c) {
        return mean(c, StageBest::speed);
    }

    /**
     * The overall table: every pupil. Keys: overall desc, mean quality desc, completed stages desc, sum of
     * ticks of the bests asc, latest achievedAt of the bests asc. Pupils equal in every key share a position.
     *
     * @param all every pupil of the session
     * @return unmodifiable rows in display order; value is the overall mean
     */
    static List<Ranked> overallTable(List<Contender> all) {
        validate(all);
        Comparator<Contender> keys = Comparator
                .comparing(LeaderboardRanking::overall, Comparator.reverseOrder())
                .thenComparing(LeaderboardRanking::quality, Comparator.reverseOrder())
                .thenComparing((Contender c) -> c.bests().size(), Comparator.reverseOrder())
                .thenComparingLong(LeaderboardRanking::sumTicks)
                .thenComparing(LeaderboardRanking::latest);
        return rank(all, keys, LeaderboardRanking::overall);
    }

    /**
     * The quality nomination: pupils with at least one best. Keys: mean quality desc, overall desc, latest
     * achievedAt asc.
     *
     * @param all every pupil of the session
     * @return unmodifiable rows in display order; value is the mean quality
     */
    static List<Ranked> qualityTable(List<Contender> all) {
        return nomination(all, LeaderboardRanking::quality);
    }

    /**
     * The speed nomination: pupils with at least one best. Keys: mean speed desc, overall desc, latest
     * achievedAt asc.
     *
     * @param all every pupil of the session
     * @return unmodifiable rows in display order; value is the mean speed
     */
    static List<Ranked> speedTable(List<Contender> all) {
        return nomination(all, LeaderboardRanking::speed);
    }

    private static List<Ranked> nomination(List<Contender> all, Function<Contender, BigDecimal> value) {
        validate(all);
        List<Contender> withBests = new ArrayList<>();
        for (Contender c : all) {
            if (!c.bests().isEmpty()) {
                withBests.add(c);
            }
        }
        Comparator<Contender> keys = Comparator
                .comparing(value, Comparator.<BigDecimal>reverseOrder())
                .thenComparing(LeaderboardRanking::overall, Comparator.reverseOrder())
                .thenComparing(LeaderboardRanking::latest);
        return rank(withBests, keys, value);
    }

    private static List<Ranked> rank(List<Contender> pool, Comparator<Contender> keys,
            Function<Contender, BigDecimal> value) {
        List<Contender> sorted = new ArrayList<>(pool);
        sorted.sort(keys.thenComparingInt(Contender::joinOrder));
        List<Ranked> rows = new ArrayList<>(sorted.size());
        int position = 0;
        Contender previous = null;
        for (int i = 0; i < sorted.size(); i++) {
            Contender c = sorted.get(i);
            if (previous == null || keys.compare(previous, c) != 0) {
                position = i + 1;
            }
            rows.add(new Ranked(c.participantId(), position, value.apply(c)));
            previous = c;
        }
        return Collections.unmodifiableList(rows);
    }

    private static BigDecimal mean(Contender c, Function<StageBest, BigDecimal> part) {
        Objects.requireNonNull(c, "contender");
        checkBests(c);
        if (c.levelsRun() < 1) {
            return ZERO;
        }
        BigDecimal sum = ZERO;
        for (StageBest b : c.bests()) {
            if (b.stageNo() <= c.levelsRun()) {
                sum = sum.add(Objects.requireNonNull(part.apply(b), "stage value"));
            }
        }
        return sum.divide(BigDecimal.valueOf(2), 3, RoundingMode.HALF_UP); // SABOTAGE B03
    }

    private static long sumTicks(Contender c) {
        long sum = 0;
        for (StageBest b : c.bests()) {
            sum += b.simulatedTicks();
        }
        return sum;
    }

    private static Instant latest(Contender c) {
        Instant latest = Instant.MIN;
        for (StageBest b : c.bests()) {
            if (b.achievedAt().isAfter(latest)) {
                latest = b.achievedAt();
            }
        }
        return latest;
    }

    private static void validate(List<Contender> all) {
        Objects.requireNonNull(all, "all");
        for (Contender c : all) {
            Objects.requireNonNull(c, "contender");
            checkBests(c);
        }
    }

    private static void checkBests(Contender c) {
        List<StageBest> bests = Objects.requireNonNull(c.bests(), "bests");
        HashSet<Integer> seen = new HashSet<>();
        for (StageBest b : bests) {
            Objects.requireNonNull(b, "best");
            if (b.stageNo() < 1) {
                throw new IllegalArgumentException("stageNo must be at least 1: " + b.stageNo());
            }
            if (!seen.add(b.stageNo())) {
                throw new IllegalArgumentException("two bests of stage " + b.stageNo());
            }
        }
    }
}
