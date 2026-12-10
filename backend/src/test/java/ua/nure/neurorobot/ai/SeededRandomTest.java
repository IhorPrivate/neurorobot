package ua.nure.neurorobot.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class SeededRandomTest {

    @Test
    void t01_nextLong_sameSeedSameSequenceOtherSeedDiffers() {
        SeededRandom a = new SeededRandom(42);
        SeededRandom b = new SeededRandom(42);
        long[] first = new long[1000];
        long[] second = new long[1000];
        for (int i = 0; i < 1000; i++) {
            first[i] = a.nextLong();
            second[i] = b.nextLong();
        }
        // goes red when the constructor ignores the seed: seeds 1 and 2 would then give the same values
        assertThat(second).containsExactly(first);

        SeededRandom one = new SeededRandom(1);
        SeededRandom two = new SeededRandom(2);
        assertThat(one.nextLong()).isNotEqualTo(two.nextLong());
        assertThat(one.nextLong()).isNotEqualTo(two.nextLong());
    }

    @Test
    void t02_state_isSixteenLowercaseHexAndRestoreContinuesTheSequence() {
        SeededRandom rng = new SeededRandom(7);
        for (int i = 0; i < 25; i++) {
            rng.nextLong();
        }
        String state = rng.state();
        assertThat(state).matches("[0-9a-f]{16}");
        assertThat(new SeededRandom(0).state()).isEqualTo("0000000000000000");

        SeededRandom restored = SeededRandom.restore(state);
        // goes red when restore adds 1 to the state: the continuation would differ at once
        for (int i = 0; i < 100; i++) {
            assertThat(restored.nextLong()).as("draw " + i).isEqualTo(rng.nextLong());
        }
        assertThat(restored.state()).isEqualTo(rng.state());

        assertThatThrownBy(() -> SeededRandom.restore(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SeededRandom.restore("abc")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SeededRandom.restore("00000000000000000")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SeededRandom.restore("000000000000000g")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void t03_ranges_doubleIntAndSeed53StayInside() {
        SeededRandom rng = new SeededRandom(2026);
        long maxSeed = 0;
        for (int i = 0; i < 10_000; i++) {
            double d = rng.nextDouble();
            assertThat(d).isGreaterThanOrEqualTo(0.0).isLessThan(1.0);
            int n = rng.nextInt(7);
            assertThat(n).isBetween(0, 6);
            long s = rng.nextSeed53();
            // goes red when nextSeed53 shifts by 10: values reach 2^54 and break the JSON-safe limit
            assertThat(s).isGreaterThanOrEqualTo(0L).isLessThan(1L << 53);
            maxSeed = Math.max(maxSeed, s);
        }
        assertThat(maxSeed).isGreaterThan(1L << 52);
        assertThat(rng.nextInt(1)).isZero();
        assertThatThrownBy(() -> rng.nextInt(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> rng.nextInt(-3)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void t04_nextLong_seedZeroGivesTheKnownSplitMix64Values() {
        SeededRandom rng = new SeededRandom(0);

        // goes red when a SplitMix64 constant changes; literals from an independent Python implementation
        assertThat(rng.nextLong()).isEqualTo(0xE220A8397B1DCDAFL);
        assertThat(rng.nextLong()).isEqualTo(0x6E789E6AA1B965F4L);
        assertThat(rng.state()).isEqualTo("3c6ef372fe94f82a");
    }
}
