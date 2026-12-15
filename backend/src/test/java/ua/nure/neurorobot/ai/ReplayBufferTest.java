package ua.nure.neurorobot.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReplayBufferTest {

    private static Transition item(int n) {
        return new Transition(new double[] {n}, n % 3, n, new double[] {n + 1}, n % 2 == 0);
    }

    @Test
    void t22_ringOrderSamplingAndRestore() {
        ReplayBuffer buffer = new ReplayBuffer(3);
        for (int n = 1; n <= 5; n++) {
            buffer.add(item(n));
        }

        // goes red when the write index is not wrapped modulo the capacity: the fourth add would fail
        assertThat(buffer.size()).isEqualTo(3);
        assertThat(buffer.capacity()).isEqualTo(3);
        assertThat(buffer.nextIndex()).isEqualTo(2);
        assertThat(buffer.get(0).reward()).isEqualTo(4.0);
        assertThat(buffer.get(1).reward()).isEqualTo(5.0);
        assertThat(buffer.get(2).reward()).isEqualTo(3.0);

        List<Transition> a = buffer.sample(8, new SeededRandom(5));
        List<Transition> b = buffer.sample(8, new SeededRandom(5));
        assertThat(a).hasSize(8);
        for (int i = 0; i < 8; i++) {
            assertThat(a.get(i)).isSameAs(b.get(i));
            assertThat(a.get(i).reward()).isBetween(3.0, 5.0);
        }
        List<Transition> c = buffer.sample(8, new SeededRandom(6));
        boolean differs = false;
        for (int i = 0; i < 8; i++) {
            differs |= a.get(i) != c.get(i);
        }
        assertThat(differs).isTrue();

        List<Transition> slots = new ArrayList<>();
        for (int i = 0; i < buffer.size(); i++) {
            slots.add(buffer.get(i));
        }
        ReplayBuffer restored = ReplayBuffer.restore(3, buffer.nextIndex(), slots);
        assertThat(restored.size()).isEqualTo(3);
        assertThat(restored.nextIndex()).isEqualTo(2);
        for (int i = 0; i < 3; i++) {
            assertThat(restored.get(i)).isSameAs(buffer.get(i));
        }
        restored.add(item(6));
        assertThat(restored.get(2).reward()).isEqualTo(6.0);
        assertThat(restored.nextIndex()).isZero();

        ReplayBuffer partial = ReplayBuffer.restore(3, 2, slots.subList(0, 2));
        assertThat(partial.size()).isEqualTo(2);
        assertThat(partial.nextIndex()).isEqualTo(2);

        assertThatThrownBy(() -> ReplayBuffer.restore(2, 0, slots)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ReplayBuffer.restore(3, 3, slots)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ReplayBuffer.restore(3, -1, slots)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ReplayBuffer.restore(3, 0, slots.subList(0, 2))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void t23_limits_zeroCapacityAndEmptySampleThrow() {
        assertThatThrownBy(() -> new ReplayBuffer(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ReplayBuffer(-4)).isInstanceOf(IllegalArgumentException.class);

        ReplayBuffer buffer = new ReplayBuffer(2);
        // goes red when the empty check is removed: nextInt(0) would throw IllegalArgumentException instead
        assertThatThrownBy(() -> buffer.sample(4, new SeededRandom(1))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> buffer.get(0)).isInstanceOf(IndexOutOfBoundsException.class);
        buffer.add(item(1));
        assertThatThrownBy(() -> buffer.get(1)).isInstanceOf(IndexOutOfBoundsException.class);
        assertThatThrownBy(() -> buffer.get(-1)).isInstanceOf(IndexOutOfBoundsException.class);
        assertThat(buffer.sample(3, new SeededRandom(1))).hasSize(3);
    }
}
