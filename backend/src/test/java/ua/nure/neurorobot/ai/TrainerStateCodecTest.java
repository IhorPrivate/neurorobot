package ua.nure.neurorobot.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TrainerStateCodecTest {

    private final DenseModelFactory factory = new DenseModelFactory();
    private final ModelArchitecture arch = factory.architecture(TestConfigs.BASE_KEYS, TestConfigs.ACTION_KEYS, List.of(2));
    private final NetworkParams target = NetworkParams.of(arch, factory.initialise(arch, 77, 0.5));

    /** A buffer of capacity 3 that has wrapped once: slots hold items 4, 2, 3 and the next write goes to slot 1. */
    private static ReplayBuffer wrappedBuffer() {
        ReplayBuffer buffer = new ReplayBuffer(3);
        for (int n = 1; n <= 4; n++) {
            buffer.add(new Transition(new double[] {n * 0.5, 0.25, 1.0, -1.0}, n % 3, n * 0.125 - 0.3,
                    new double[] {0.0, n * 0.25, -0.75, 1.0}, n % 2 == 0));
        }
        return buffer;
    }

    private static void assertSameReplay(ReplayBuffer actual, ReplayBuffer expected) {
        assertThat(actual.capacity()).isEqualTo(expected.capacity());
        assertThat(actual.size()).isEqualTo(expected.size());
        assertThat(actual.nextIndex()).isEqualTo(expected.nextIndex());
        for (int i = 0; i < expected.size(); i++) {
            Transition x = actual.get(i);
            Transition y = expected.get(i);
            assertThat(Arrays.equals(x.state(), y.state())).as("state " + i).isTrue();
            assertThat(x.action()).as("action " + i).isEqualTo(y.action());
            assertThat(x.reward()).as("reward " + i).isEqualTo(y.reward());
            assertThat(Arrays.equals(x.nextState(), y.nextState())).as("nextState " + i).isTrue();
            assertThat(x.terminal()).as("terminal " + i).isEqualTo(y.terminal());
        }
    }

    private static void assertSameNetwork(NetworkParams actual, NetworkParams expected) {
        for (int k = 0; k < expected.w.length; k++) {
            assertThat(Arrays.equals(actual.w[k], expected.w[k])).as("w " + k).isTrue();
            assertThat(Arrays.equals(actual.b[k], expected.b[k])).as("b " + k).isTrue();
        }
    }

    private static void assertJsonTypes(Object value) {
        if (value instanceof Map<?, ?> m) {
            for (Map.Entry<?, ?> e : m.entrySet()) {
                assertThat(e.getKey()).isInstanceOf(String.class);
                assertJsonTypes(e.getValue());
            }
        } else if (value instanceof List<?> l) {
            for (Object o : l) {
                assertJsonTypes(o);
            }
        } else {
            assertThat(value).isNotNull();
            assertThat(value).isInstanceOfAny(String.class, Integer.class, Long.class, Double.class, Boolean.class);
        }
    }

    @Test
    void t31_encodeDecode_roundTripKeepsEverythingInJsonTypes() {
        ReplayBuffer replay = wrappedBuffer();
        long stepCount = 6_000_000_000L;

        Map<String, Object> encoded = TrainerStateCodec.encode(target, replay, stepCount);
        DecodedTrainerState decoded = TrainerStateCodec.decode(encoded, arch);

        // goes red when replayNext is not written: decode fails or the next write goes to the wrong slot
        assertSameNetwork(decoded.target(), target);
        assertSameReplay(decoded.replay(), replay);
        assertThat(decoded.replay().nextIndex()).isEqualTo(1);
        assertThat(decoded.stepCount()).isEqualTo(stepCount);
        assertThat(encoded).containsKeys("format", "stepCount", "targetWeights", "targetBiases", "replayCapacity", "replayNext", "replay");
        assertThat(encoded.get("stepCount")).isInstanceOf(Long.class);
        assertThat(encoded.get("replayNext")).isEqualTo(1);
        assertJsonTypes(encoded);
    }

    @Test
    void t32_decode_acceptsWhatAJsonParserReturns() {
        ReplayBuffer replay = wrappedBuffer();
        for (long stepCount : new long[] {4_000L, 6_000_000_000L}) {
            Map<String, Object> encoded = TrainerStateCodec.encode(target, replay, stepCount);
            for (JsonLike.Style style : JsonLike.Style.values()) {
                Map<String, Object> copy = JsonLike.copy(encoded, style);

                // goes red when stepCount is cast with (Long): an Integer from the parser would not decode
                DecodedTrainerState decoded = TrainerStateCodec.decode(copy, arch);

                assertThat(decoded.stepCount()).as(style + " " + stepCount).isEqualTo(stepCount);
                assertSameNetwork(decoded.target(), target);
                assertSameReplay(decoded.replay(), replay);
            }
        }
        Map<String, Object> small = JsonLike.copy(TrainerStateCodec.encode(target, replay, 4_000L), JsonLike.Style.BIG_DECIMAL);
        assertThat(small.get("stepCount")).isInstanceOf(Integer.class);
        assertThat(((List<?>) small.get("targetBiases")).get(0)).isInstanceOf(List.class);
        assertThat(((List<?>) ((List<?>) small.get("targetBiases")).get(1)).get(0)).isInstanceOf(BigDecimal.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void t33_decode_rejectsMissingKeysUnknownFormatAndWrongShapes() {
        ReplayBuffer replay = wrappedBuffer();
        Map<String, Object> good = TrainerStateCodec.encode(target, replay, 10);

        for (String key : good.keySet()) {
            Map<String, Object> broken = new LinkedHashMap<>(good);
            broken.remove(key);
            assertThatThrownBy(() -> TrainerStateCodec.decode(broken, arch)).as("missing " + key)
                    .isInstanceOf(IllegalArgumentException.class);
        }
        Map<String, Object> otherFormat = new LinkedHashMap<>(good);
        otherFormat.put("format", "dqn-simple/2");
        assertThatThrownBy(() -> TrainerStateCodec.decode(otherFormat, arch)).isInstanceOf(IllegalArgumentException.class);
        Map<String, Object> wrongType = new LinkedHashMap<>(good);
        wrongType.put("stepCount", "ten");
        assertThatThrownBy(() -> TrainerStateCodec.decode(wrongType, arch)).isInstanceOf(IllegalArgumentException.class);
        Map<String, Object> listNotList = new LinkedHashMap<>(good);
        listNotList.put("replay", "none");
        assertThatThrownBy(() -> TrainerStateCodec.decode(listNotList, arch)).isInstanceOf(IllegalArgumentException.class);

        // goes red when the shape check against the architecture is removed
        List<Object> shortWeights = new ArrayList<>((List<?>) good.get("targetWeights"));
        List<Object> firstTensor = new ArrayList<>((List<?>) shortWeights.get(0));
        firstTensor.remove(0);
        shortWeights.set(0, firstTensor);
        Map<String, Object> wrongShape = new LinkedHashMap<>(good);
        wrongShape.put("targetWeights", shortWeights);
        assertThatThrownBy(() -> TrainerStateCodec.decode(wrongShape, arch)).isInstanceOf(IllegalArgumentException.class);

        List<Object> shortBiases = new ArrayList<>((List<?>) good.get("targetBiases"));
        shortBiases.set(1, List.of(0.0));
        Map<String, Object> wrongBias = new LinkedHashMap<>(good);
        wrongBias.put("targetBiases", shortBiases);
        assertThatThrownBy(() -> TrainerStateCodec.decode(wrongBias, arch)).isInstanceOf(IllegalArgumentException.class);

        List<Object> oneTensor = new ArrayList<Object>((List<?>) good.get("targetWeights")).subList(0, 1);
        Map<String, Object> tensorCount = new LinkedHashMap<>(good);
        tensorCount.put("targetWeights", oneTensor);
        assertThatThrownBy(() -> TrainerStateCodec.decode(tensorCount, arch)).isInstanceOf(IllegalArgumentException.class);

        ModelArchitecture direct = factory.architecture(TestConfigs.BASE_KEYS, TestConfigs.ACTION_KEYS, List.of());
        assertThatThrownBy(() -> TrainerStateCodec.decode(good, direct)).isInstanceOf(IllegalArgumentException.class);

        List<Object> slots = new ArrayList<>((List<?>) good.get("replay"));
        Map<String, Object> badSlot = new LinkedHashMap<>((Map<String, Object>) slots.get(0));
        badSlot.put("s", List.of(1.0, 2.0));
        assertReplayRejected(good, slots, badSlot);
        Map<String, Object> badAction = new LinkedHashMap<>((Map<String, Object>) slots.get(0));
        badAction.put("a", 3);
        assertReplayRejected(good, slots, badAction);
        Map<String, Object> badFlag = new LinkedHashMap<>((Map<String, Object>) slots.get(0));
        badFlag.put("t", 1);
        assertReplayRejected(good, slots, badFlag);
        assertReplayRejected(good, slots, "not an object");

        Map<String, Object> badNext = new LinkedHashMap<>(good);
        badNext.put("replayNext", 3);
        assertThatThrownBy(() -> TrainerStateCodec.decode(badNext, arch)).isInstanceOf(IllegalArgumentException.class);
    }

    private void assertReplayRejected(Map<String, Object> good, List<Object> slots, Object replacement) {
        List<Object> changed = new ArrayList<>(slots);
        changed.set(0, replacement);
        Map<String, Object> state = new LinkedHashMap<>(good);
        state.put("replay", changed);
        assertThatThrownBy(() -> TrainerStateCodec.decode(state, arch)).isInstanceOf(IllegalArgumentException.class);
    }
}
