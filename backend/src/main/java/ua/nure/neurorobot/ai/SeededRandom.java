package ua.nure.neurorobot.ai;

/**
 * Deterministic SplitMix64 generator. The same seed gives the same sequence on every JVM; the state can be written
 * as 16 hex digits and restored, so a paused training run continues bit for bit.
 */
public final class SeededRandom {

    private long state;

    /** @param seed initial state */
    public SeededRandom(long seed) {
        this.state = seed;
    }

    /** @return next 64 random bits */
    public long nextLong() {
        state += 0x9E3779B97F4A7C15L;
        long z = state;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /** @return uniform value in [0, 1) with 53 random bits */
    public double nextDouble() {
        return (nextLong() >>> 11) * 0x1.0p-53;
    }

    /**
     * @param bound exclusive upper bound, at least 1
     * @return value in [0, bound)
     * @throws IllegalArgumentException when {@code bound < 1}
     */
    public int nextInt(int bound) {
        if (bound < 1) {
            throw new IllegalArgumentException("bound must be positive: " + bound);
        }
        return (int) ((nextLong() >>> 1) % bound);
    }

    /** @return value in 0..2^53-1, safe to store in a JSON number */
    public long nextSeed53() {
        return nextLong() >>> 11;
    }

    /** @return the state as 16 lowercase hex digits */
    public String state() {
        return String.format("%016x", state);
    }

    /**
     * @param state 16 hex digits written by {@link #state()}
     * @return generator continuing from that state
     * @throws IllegalArgumentException when {@code state} is not 16 hex digits
     */
    public static SeededRandom restore(String state) {
        if (state == null || state.length() != 16) {
            throw new IllegalArgumentException("state must be 16 hex digits");
        }
        for (int i = 0; i < 16; i++) {
            if (Character.digit(state.charAt(i), 16) < 0) {
                throw new IllegalArgumentException("state must be 16 hex digits");
            }
        }
        return new SeededRandom(Long.parseUnsignedLong(state, 16));
    }
}
