package ua.nure.neurorobot.scores.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Rows T05 to T10: the means, the order and the places of the three tables (D3, D4). */
class LeaderboardRankingTest {

    private static final Instant T0 = Instant.parse("2026-12-14T10:00:00Z");

    private static StageBest best(int stage, String quality, String speed, String combined, int ticks, Instant at) {
        return new StageBest(stage, UUID.randomUUID(), 1, new BigDecimal(quality), new BigDecimal(speed),
                new BigDecimal(combined), ticks, at);
    }

    /** One stage-1 best with the same value for quality and speed. */
    private static StageBest one(String quality, String combined, int ticks, Instant at) {
        return best(1, quality, quality, combined, ticks, at);
    }

    private static Contender pupil(int joinOrder, StageBest... bests) {
        return new Contender(UUID.randomUUID(), joinOrder, List.of(bests), 2);
    }

    private static Contender pupilOf(int levelsRun, int joinOrder, StageBest... bests) {
        return new Contender(UUID.randomUUID(), joinOrder, List.of(bests), levelsRun);
    }

    /** {@code count} bests of the levels 1 to count with one value for quality, speed and combined. */
    private static StageBest[] levels(int count, String value) {
        StageBest[] bests = new StageBest[count];
        for (int i = 0; i < count; i++) {
            bests[i] = best(i + 1, value, value, value, 9, T0);
        }
        return bests;
    }

    private static List<UUID> ids(List<Ranked> table) {
        List<UUID> ids = new ArrayList<>();
        for (Ranked r : table) {
            ids.add(r.participantId());
        }
        return ids;
    }

    private static List<Integer> places(List<Ranked> table) {
        List<Integer> places = new ArrayList<>();
        for (Ranked r : table) {
            places.add(r.position());
        }
        return places;
    }

    @Test
    @DisplayName("T05 B01 means: a missing stage counts 0.000, (a + b) / 2 rounded HALF_UP to scale 3, for overall, quality and speed")
    void means_missingStageIsZero_halfUpScaleThree() {
        // red when the sum is divided by the number of stages with a best (80.001 alone would stay 80.001)
        Contender alone = pupil(0, best(1, "80.001", "80.001", "80.001", 9, T0));
        Contender both = pupil(1, best(1, "70.000", "10.000", "70.000", 9, T0), best(2, "85.000", "11.000", "85.000", 9, T0));
        Contender none = pupil(2);

        assertThat(LeaderboardRanking.overall(alone)).isEqualTo(new BigDecimal("40.001"));
        assertThat(LeaderboardRanking.quality(alone)).isEqualTo(new BigDecimal("40.001"));
        assertThat(LeaderboardRanking.speed(alone)).isEqualTo(new BigDecimal("40.001"));
        assertThat(LeaderboardRanking.overall(both)).isEqualTo(new BigDecimal("77.500"));
        assertThat(LeaderboardRanking.quality(both)).isEqualTo(new BigDecimal("77.500"));
        assertThat(LeaderboardRanking.speed(both)).isEqualTo(new BigDecimal("10.500"));
        assertThat(LeaderboardRanking.overall(none)).isEqualTo(new BigDecimal("0.000"));
        assertThat(LeaderboardRanking.quality(none)).isEqualTo(new BigDecimal("0.000"));
        assertThat(LeaderboardRanking.speed(none)).isEqualTo(new BigDecimal("0.000"));
    }

    /** The better pupil joins second, so that the join order never decides; the list holds the worse one first. */
    private static void assertFirst(Contender better, Contender worse) {
        List<Ranked> table = LeaderboardRanking.overallTable(List.of(worse, better));
        assertThat(ids(table)).isEqualTo(List.of(better.participantId(), worse.participantId()));
        assertThat(places(table)).isEqualTo(List.of(1, 2));
    }

    @Test
    @DisplayName("T06 B02 the overall order uses overall, mean quality, completed stages, sum of ticks and latest achievedAt, in turn")
    void overallTable_keysInTurn() {
        // red when the completed-stages key is removed (the pair of key 3 then falls to the ticks and swaps)
        Instant later = T0.plusSeconds(60);

        // key 1: overall (the loser has the better quality, fewer ticks and the earlier time)
        assertFirst(pupil(1, one("50.000", "90.000", 50, later)), pupil(0, one("90.000", "80.000", 1, T0)));
        // key 2: mean quality, equal overall
        assertFirst(pupil(1, one("90.000", "80.000", 50, later)), pupil(0, one("60.000", "80.000", 1, T0)));
        // key 3: completed stages, equal overall (40.000) and equal mean quality (50.000)
        assertFirst(pupil(1, best(1, "50.000", "50.000", "40.000", 100, later), best(2, "50.000", "50.000", "40.000", 100, later)),
                pupil(0, one("100.000", "80.000", 1, T0)));
        // key 4: sum of ticks, everything above equal
        assertFirst(pupil(1, one("70.000", "80.000", 10, later)), pupil(0, one("70.000", "80.000", 20, T0)));
        // key 5: the earlier latest achievedAt
        assertFirst(pupil(1, one("70.000", "80.000", 10, T0)), pupil(0, one("70.000", "80.000", 10, later)));
    }

    @Test
    @DisplayName("T07 B02 pupils equal in every key share a place and the next place is skipped (1, 2, 2, 4); join order inside a place; pupils without a best share the last place")
    void overallTable_competitionRanking() {
        // red when the places are the indices of the rows (1, 2, 3, 4, 5, 6)
        Contender top = pupil(0, one("90.000", "90.000", 9, T0));
        Contender p = pupil(1, one("70.000", "70.000", 9, T0));
        Contender q = pupil(2, one("70.000", "70.000", 9, T0));
        Contender low = pupil(3, one("50.000", "50.000", 9, T0));
        Contender n1 = pupil(4);
        Contender n2 = pupil(5);

        List<Ranked> table = LeaderboardRanking.overallTable(List.of(n2, q, low, n1, p, top));

        assertThat(ids(table)).isEqualTo(List.of(top.participantId(), p.participantId(), q.participantId(), low.participantId(),
                n1.participantId(), n2.participantId()));
        assertThat(places(table)).isEqualTo(List.of(1, 2, 2, 4, 5, 5));
        assertThat(table.get(1).value()).isEqualTo(new BigDecimal("35.000"));
        assertThat(table.get(4).value()).isEqualTo(new BigDecimal("0.000"));
    }

    @Test
    @DisplayName("T08 B02 the nominations hold only pupils with a best, ordered by value, then overall, then achievedAt")
    void nominationTables_onlyPupilsWithABest_orderedByValueOverallThenTime() {
        // red when pupils without a best are listed too
        Instant later = T0.plusSeconds(60);
        Contender c1 = pupil(0, best(1, "90.000", "100.000", "10.000", 9, T0));
        Contender c2 = pupil(1, best(1, "90.000", "60.000", "30.000", 9, later));
        Contender c3 = pupil(2, best(1, "90.000", "60.000", "30.000", 9, T0));
        Contender c4 = pupil(3, best(1, "100.000", "20.000", "10.000", 9, T0));
        Contender none = pupil(4);
        List<Contender> all = List.of(none, c1, c2, c3, c4);

        List<Ranked> quality = LeaderboardRanking.qualityTable(all);
        List<Ranked> speed = LeaderboardRanking.speedTable(all);

        assertThat(ids(quality)).isEqualTo(List.of(c4.participantId(), c3.participantId(), c2.participantId(), c1.participantId()));
        assertThat(places(quality)).isEqualTo(List.of(1, 2, 3, 4));
        assertThat(quality.get(0).value()).isEqualTo(new BigDecimal("50.000"));
        assertThat(quality.get(3).value()).isEqualTo(new BigDecimal("45.000"));
        assertThat(ids(speed)).isEqualTo(List.of(c1.participantId(), c3.participantId(), c2.participantId(), c4.participantId()));
        assertThat(places(speed)).isEqualTo(List.of(1, 2, 3, 4));
        assertThat(speed.get(0).value()).isEqualTo(new BigDecimal("50.000"));
        assertThat(speed.get(3).value()).isEqualTo(new BigDecimal("10.000"));
    }

    @Test
    @DisplayName("T09 B07 stage 0 or two bests of a stage: IllegalArgumentException; null: NullPointerException; empty list: three empty tables")
    void inputRules_badStagesAndNulls_areRejected_emptyListGivesEmptyTables() {
        // red when the duplicate-stage check is removed, or only the stages 1 and 2 are accepted
        Contender stageZero = pupil(0, best(0, "50.000", "50.000", "50.000", 9, T0));
        Contender stageFive = pupilOf(5, 1, best(5, "50.000", "50.000", "50.000", 9, T0));
        Contender twice = pupil(0, one("50.000", "50.000", 9, T0), one("60.000", "60.000", 9, T0));
        Contender fine = pupil(0, one("50.000", "50.000", 9, T0));

        for (Contender bad : List.of(stageZero, twice)) {
            assertThatThrownBy(() -> LeaderboardRanking.overallTable(List.of(fine, bad))).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> LeaderboardRanking.qualityTable(List.of(fine, bad))).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> LeaderboardRanking.speedTable(List.of(fine, bad))).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> LeaderboardRanking.overall(bad)).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> LeaderboardRanking.quality(bad)).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> LeaderboardRanking.speed(bad)).isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> LeaderboardRanking.overallTable(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> LeaderboardRanking.qualityTable(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> LeaderboardRanking.speedTable(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> LeaderboardRanking.overall(null)).isInstanceOf(NullPointerException.class);
        List<Contender> withNull = new ArrayList<>();
        withNull.add(null);
        assertThatThrownBy(() -> LeaderboardRanking.overallTable(withNull)).isInstanceOf(NullPointerException.class);

        assertThat(LeaderboardRanking.overall(stageFive)).isEqualTo(new BigDecimal("10.000"));
        assertThat(LeaderboardRanking.overallTable(List.of(fine, stageFive))).hasSize(2);

        assertThat(LeaderboardRanking.overallTable(List.of())).isEmpty();
        assertThat(LeaderboardRanking.qualityTable(List.of())).isEmpty();
        assertThat(LeaderboardRanking.speedTable(List.of())).isEmpty();
        assertThatThrownBy(() -> LeaderboardRanking.overallTable(List.of()).add(null)).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    @DisplayName("T10 B02 the tables do not depend on the order of the input list")
    void tables_shuffledInput_sameTables() {
        // red when ties are broken by the index in the input list instead of the join order
        Instant later = T0.plusSeconds(60);
        List<Contender> all = new ArrayList<>();
        all.add(pupil(0, one("90.000", "90.000", 9, T0)));
        all.add(pupil(1, one("70.000", "70.000", 9, T0)));
        all.add(pupil(2, one("70.000", "70.000", 9, T0)));
        all.add(pupil(3, one("70.000", "70.000", 9, later)));
        all.add(pupil(4, best(1, "60.000", "60.000", "60.000", 9, T0), best(2, "60.000", "60.000", "60.000", 12, later)));
        all.add(pupil(5));
        all.add(pupil(6));
        all.add(pupil(7, one("50.000", "50.000", 9, T0)));
        all.add(pupil(8, one("50.000", "50.000", 9, T0)));
        List<Ranked> overall = LeaderboardRanking.overallTable(all);
        List<Ranked> quality = LeaderboardRanking.qualityTable(all);
        List<Ranked> speed = LeaderboardRanking.speedTable(all);

        for (long seed = 1; seed <= 30; seed++) {
            List<Contender> shuffled = new ArrayList<>(all);
            Collections.shuffle(shuffled, new Random(seed));
            assertThat(LeaderboardRanking.overallTable(shuffled)).as("overall, seed " + seed).isEqualTo(overall);
            assertThat(LeaderboardRanking.qualityTable(shuffled)).as("quality, seed " + seed).isEqualTo(quality);
            assertThat(LeaderboardRanking.speedTable(shuffled)).as("speed, seed " + seed).isEqualTo(speed);
        }
    }

    // red when: the sum is divided by 2 and not by the levels run
    @Test
    @DisplayName("B03 the divisor is the number of levels run, and a level run without a success counts 0")
    void B03_means_divideByTheLevelsRun() {
        StageBest only = best(1, "80.001", "80.001", "80.001", 9, T0);
        assertThat(LeaderboardRanking.overall(pupilOf(1, 0, only))).isEqualTo(new BigDecimal("80.001"));
        assertThat(LeaderboardRanking.overall(pupilOf(2, 0, only))).isEqualTo(new BigDecimal("40.001"));
        assertThat(LeaderboardRanking.overall(pupilOf(3, 0, only))).isEqualTo(new BigDecimal("26.667"));
        assertThat(LeaderboardRanking.overall(pupilOf(5, 0, only))).isEqualTo(new BigDecimal("16.000"));

        Contender allFive = pupilOf(5, 0, best(1, "100.000", "100.000", "100.000", 9, T0),
                best(2, "90.000", "90.000", "90.000", 9, T0), best(3, "80.000", "80.000", "80.000", 9, T0),
                best(4, "70.000", "70.000", "70.000", 9, T0), best(5, "60.000", "60.000", "60.000", 9, T0));
        assertThat(LeaderboardRanking.overall(allFive)).isEqualTo(new BigDecimal("80.000"));

        Contender gap = pupilOf(3, 0, best(1, "90.000", "30.000", "60.000", 9, T0), best(3, "60.000", "15.000", "45.000", 9, T0));
        assertThat(LeaderboardRanking.overall(gap)).isEqualTo(new BigDecimal("35.000"));
        assertThat(LeaderboardRanking.quality(gap)).isEqualTo(new BigDecimal("50.000"));
        assertThat(LeaderboardRanking.speed(gap)).isEqualTo(new BigDecimal("15.000"));
    }

    // red when: the line that returns 0.000 while no level was run is removed (division by zero)
    @Test
    @DisplayName("B04 with no level run every mean is 0.000 and the three tables are built")
    void B04_means_noLevelRun_areZero() {
        Contender withBest = pupilOf(0, 0, best(1, "80.000", "70.000", "75.000", 9, T0));
        Contender none = pupilOf(0, 1);
        BigDecimal zero = new BigDecimal("0.000");

        assertThat(LeaderboardRanking.overall(withBest)).isEqualTo(zero);
        assertThat(LeaderboardRanking.quality(withBest)).isEqualTo(zero);
        assertThat(LeaderboardRanking.speed(withBest)).isEqualTo(zero);
        assertThat(LeaderboardRanking.overall(none)).isEqualTo(zero);
        assertThat(LeaderboardRanking.overallTable(List.of(withBest, none))).hasSize(2);
        assertThat(LeaderboardRanking.qualityTable(List.of(withBest, none))).hasSize(1);
        assertThat(LeaderboardRanking.speedTable(List.of(withBest, none))).hasSize(1);
    }

    // red when: the test that leaves out the bests above the levels run is removed
    @Test
    @DisplayName("B05 a best above the levels run is not counted")
    void B05_means_bestAboveTheLevelsRun_isLeftOut() {
        Contender c = pupilOf(1, 0, best(1, "80.000", "80.000", "80.000", 9, T0), best(2, "60.000", "60.000", "60.000", 9, T0));

        assertThat(LeaderboardRanking.overall(c)).isEqualTo(new BigDecimal("80.000"));
        assertThat(LeaderboardRanking.quality(c)).isEqualTo(new BigDecimal("80.000"));
        assertThat(LeaderboardRanking.speed(c)).isEqualTo(new BigDecimal("80.000"));
    }

    // red when: the sum is divided by 2 and not by the five levels run
    @Test
    @DisplayName("B06 over five levels the means rank the pupils, and the completed stages break a tie")
    void B06_tables_fiveLevels_orderAndValues() {
        Contender steady = pupilOf(5, 1, levels(5, "50.000"));
        Contender twoPerfect = pupilOf(5, 0, levels(2, "100.000"));
        List<Contender> first = List.of(twoPerfect, steady);

        for (List<Ranked> table : List.of(LeaderboardRanking.overallTable(first), LeaderboardRanking.qualityTable(first),
                LeaderboardRanking.speedTable(first))) {
            assertThat(ids(table)).isEqualTo(List.of(steady.participantId(), twoPerfect.participantId()));
            assertThat(table.get(0).value()).isEqualTo(new BigDecimal("50.000"));
            assertThat(table.get(1).value()).isEqualTo(new BigDecimal("40.000"));
        }

        Contender five = pupilOf(5, 1, levels(5, "30.000"));
        Contender three = pupilOf(5, 0, levels(3, "50.000"));
        List<Ranked> tie = LeaderboardRanking.overallTable(List.of(three, five));
        assertThat(ids(tie)).isEqualTo(List.of(five.participantId(), three.participantId()));
        assertThat(places(tie)).isEqualTo(List.of(1, 2));
        assertThat(tie.get(0).value()).isEqualTo(new BigDecimal("30.000"));
        assertThat(tie.get(1).value()).isEqualTo(new BigDecimal("30.000"));
    }
}
