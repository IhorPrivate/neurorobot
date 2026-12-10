package ua.nure.neurorobot.ai;

import java.util.ArrayList;
import java.util.List;

/** Fixed-capacity ring buffer of transitions with uniform sampling by a seeded generator. */
final class ReplayBuffer {

    private final Transition[] slots;
    private int next;
    private int size;

    /**
     * Creates an empty buffer.
     *
     * @param capacity number of slots, at least 1
     * @throws IllegalArgumentException when capacity is below 1
     */
    ReplayBuffer(int capacity) {
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity must be at least 1");
        }
        this.slots = new Transition[capacity];
    }

    /** Stores a transition in the next slot, overwriting the oldest one when full. */
    void add(Transition t) {
        slots[next] = t;
        next = (next + 1) % slots.length;
        size = Math.min(size + 1, slots.length);
    }

    /** Number of stored transitions. */
    int size() {
        return size;
    }

    /** Number of slots. */
    int capacity() {
        return slots.length;
    }

    /** Slot that the next {@link #add} writes to. */
    int nextIndex() {
        return next;
    }

    /** Transition in a slot, 0 to size - 1. */
    Transition get(int slot) {
        if (slot < 0 || slot >= size) {
            throw new IndexOutOfBoundsException("slot " + slot + " of " + size);
        }
        return slots[slot];
    }

    /**
     * Draws {@code batchSize} transitions uniformly, with replacement, in draw order.
     *
     * @throws IllegalStateException when the buffer is empty
     */
    List<Transition> sample(int batchSize, SeededRandom rng) {
        if (size == 0) {
            throw new IllegalStateException("replay buffer is empty");
        }
        List<Transition> batch = new ArrayList<>(batchSize);
        for (int i = 0; i < batchSize; i++) {
            batch.add(get(rng.nextInt(size)));
        }
        return batch;
    }

    /**
     * Rebuilds a buffer from stored slots.
     *
     * @param capacity  number of slots
     * @param nextIndex slot the next add writes to
     * @param slots     slots 0 to size - 1
     * @throws IllegalArgumentException on inconsistent arguments
     */
    static ReplayBuffer restore(int capacity, int nextIndex, List<Transition> slots) {
        ReplayBuffer buffer = new ReplayBuffer(capacity);
        if (slots.size() > capacity || nextIndex < 0 || nextIndex >= capacity) {
            throw new IllegalArgumentException("inconsistent replay buffer state");
        }
        if (slots.size() < capacity && nextIndex != slots.size()) {
            throw new IllegalArgumentException("inconsistent replay buffer state");
        }
        for (int i = 0; i < slots.size(); i++) {
            buffer.slots[i] = slots.get(i);
        }
        buffer.size = slots.size();
        buffer.next = nextIndex;
        return buffer;
    }
}
