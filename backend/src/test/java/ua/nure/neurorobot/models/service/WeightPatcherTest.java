package ua.nure.neurorobot.models.service;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.nure.neurorobot.models.service.ModelTestData.assertCode;
import static ua.nure.neurorobot.models.service.ModelTestData.referenceDirect;
import static ua.nure.neurorobot.models.service.ModelTestData.referenceHidden;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.models.dto.BiasChangeDto;
import ua.nure.neurorobot.models.dto.WeightChangeDto;

class WeightPatcherTest {

    private static final List<String> ALL = List.of("w:*:*:*", "b:*:*");
    private static final double STEP = 0.05;

    private static WeightChangeDto w(Integer layer, Integer to, Integer from, Double value) {
        return new WeightChangeDto(layer, to, from, value);
    }

    private static BiasChangeDto b(Integer layer, Integer index, Double value) {
        return new BiasChangeDto(layer, index, value);
    }

    private static ModelParameters apply(List<WeightChangeDto> changes, List<BiasChangeDto> biases) {
        return WeightPatcher.apply(referenceDirect(), changes, biases, ALL, 1.0, STEP);
    }

    @Test
    @DisplayName("T06 a weight lands at values[to * cols + from], a bias at biases[layer][index]; the rest and the input stay")
    void apply_weightAndBias_changesOnlyThoseEntriesOnACopy() {
        ModelParameters current = referenceDirect();
        double[] weightsBefore = current.weights().get(0).values().clone();
        double[] biasesBefore = current.biases().get(0).clone();

        ModelParameters result = WeightPatcher.apply(current, List.of(w(0, 1, 3, 0.25)), List.of(b(0, 1, -0.5)), ALL, 1.0, STEP);

        double[] expectedWeights = weightsBefore.clone();
        expectedWeights[1 * 4 + 3] = 0.25;
        double[] expectedBiases = biasesBefore.clone();
        expectedBiases[1] = -0.5;
        assertThat(result.weights().get(0).values()).containsExactly(expectedWeights);
        assertThat(result.biases().get(0)).containsExactly(expectedBiases);
        assertThat(result.weights().get(0).rows()).isEqualTo(3);
        assertThat(result.weights().get(0).cols()).isEqualTo(4);
        assertThat(result.schemaVersion()).isEqualTo(current.schemaVersion());
        assertThat(current.weights().get(0).values()).containsExactly(weightsBefore);
        assertThat(current.biases().get(0)).containsExactly(biasesBefore);

        // a bias-only request leaves every weight as it was
        ModelParameters biasOnly = WeightPatcher.apply(current, null, List.of(b(0, 2, 0.1)), ALL, 1.0, STEP);
        assertThat(biasOnly.weights().get(0).values()).containsExactly(weightsBefore);
        assertThat(biasOnly.biases().get(0)).containsExactly(0.0, 0.05, 0.1);

        // the second weight layer of a hidden model is indexed with its own column count
        ModelParameters hidden = referenceHidden();
        ModelParameters second = WeightPatcher.apply(hidden, List.of(w(1, 2, 0, -0.75)), null, ALL, 1.0, STEP);
        assertThat(second.weights().get(1).values()).containsExactly(1.0, 0.0, 0.0, 0.5, -0.75, -0.5);
        assertThat(second.weights().get(0).values()).containsExactly(hidden.weights().get(0).values());
        // red when the flat index is computed as from * rows + to
    }

    @Test
    @DisplayName("T07 WEIGHT_INDEX_OUT_OF_RANGE for layer == size, to == rows, from == cols and bias index == length")
    void apply_indexBeyondTheTensor_throwsIndexOutOfRange() {
        for (WeightChangeDto outside : List.of(w(1, 0, 0, 0.5), w(0, 3, 0, 0.5), w(0, 0, 4, 0.5),
                w(-1, 0, 0, 0.5), w(0, -1, 0, 0.5), w(0, 0, -1, 0.5))) {
            assertCode(() -> apply(List.of(outside), null), ProblemCode.WEIGHT_INDEX_OUT_OF_RANGE);
        }
        for (BiasChangeDto outside : List.of(b(0, 3, 0.5), b(1, 0, 0.5), b(-1, 0, 0.5), b(0, -1, 0.5))) {
            assertCode(() -> apply(null, List.of(outside)), ProblemCode.WEIGHT_INDEX_OUT_OF_RANGE);
        }
        // the last valid positions are accepted
        ModelParameters edge = apply(List.of(w(0, 2, 3, 0.5)), List.of(b(0, 2, 0.5)));
        assertThat(edge.weights().get(0).values()[11]).isEqualTo(0.5);
        assertThat(edge.biases().get(0)[2]).isEqualTo(0.5);
        // red when the from check is "from > cols": position (0,0,4) is then accepted
    }

    @Test
    @DisplayName("T08 WEIGHT_NOT_EDITABLE for empty or non-matching selectors; an unknown index is reported first")
    void apply_selectorsDoNotAllow_throwsNotEditableAfterTheIndexCheck() {
        assertCode(() -> WeightPatcher.apply(referenceDirect(), List.of(w(0, 0, 0, 0.5)), null, List.of(), 1.0, STEP),
                ProblemCode.WEIGHT_NOT_EDITABLE);
        assertCode(() -> WeightPatcher.apply(referenceDirect(), List.of(w(0, 1, 1, 0.5)), null, List.of("w:0:0:0"), 1.0, STEP),
                ProblemCode.WEIGHT_NOT_EDITABLE);
        assertCode(() -> WeightPatcher.apply(referenceDirect(), null, List.of(b(0, 0, 0.5)), List.of("w:*:*:*"), 1.0, STEP),
                ProblemCode.WEIGHT_NOT_EDITABLE);
        assertCode(() -> WeightPatcher.apply(referenceDirect(), List.of(w(0, 0, 0, 0.5)), null, List.of("b:*:*"), 1.0, STEP),
                ProblemCode.WEIGHT_NOT_EDITABLE);

        assertCode(() -> WeightPatcher.apply(referenceDirect(), List.of(w(0, 3, 0, 0.5)), null, List.of(), 1.0, STEP),
                ProblemCode.WEIGHT_INDEX_OUT_OF_RANGE);
        assertCode(() -> WeightPatcher.apply(referenceDirect(), null, List.of(b(0, 3, 0.5)), List.of(), 1.0, STEP),
                ProblemCode.WEIGHT_INDEX_OUT_OF_RANGE);
        // red when the selector is checked before the index
    }

    @Test
    @DisplayName("T09 step 0.05: 0.07 is refused, 0.15000000000000002 is stored as exactly 0.15, -1 and 1 are accepted")
    void apply_valueOnOffTheGrid_refusesOrSnapsToTheGrid() {
        assertCode(() -> apply(List.of(w(0, 0, 0, 0.07)), null), ProblemCode.VALIDATION_FAILED);
        assertCode(() -> apply(null, List.of(b(0, 0, 0.07))), ProblemCode.VALIDATION_FAILED);

        ModelParameters snapped = apply(List.of(w(0, 2, 3, 0.15000000000000002)), null);
        assertThat(snapped.weights().get(0).values()[11]).isEqualTo(0.15);

        ModelParameters bounds = apply(List.of(w(0, 0, 0, -1.0), w(0, 0, 1, 1.0)), null);
        assertThat(bounds.weights().get(0).values()[0]).isEqualTo(-1.0);
        assertThat(bounds.weights().get(0).values()[1]).isEqualTo(1.0);
        // red when the grid check is removed: 0.07 is then stored
    }

    @Test
    @DisplayName("T10 clip 0.5: 0.55 is refused, 0.5 is accepted; a missing or non-finite value is refused")
    void apply_valueBeyondTheManifestClip_isRefused() {
        assertCode(() -> WeightPatcher.apply(referenceDirect(), List.of(w(0, 0, 0, 0.55)), null, ALL, 0.5, STEP),
                ProblemCode.VALIDATION_FAILED);
        assertCode(() -> WeightPatcher.apply(referenceDirect(), List.of(w(0, 0, 0, -0.55)), null, ALL, 0.5, STEP),
                ProblemCode.VALIDATION_FAILED);
        assertCode(() -> WeightPatcher.apply(referenceDirect(), null, List.of(b(0, 0, 0.55)), ALL, 0.5, STEP),
                ProblemCode.VALIDATION_FAILED);
        ModelParameters atClip = WeightPatcher.apply(referenceDirect(), List.of(w(0, 0, 0, 0.5)), null, ALL, 0.5, STEP);
        assertThat(atClip.weights().get(0).values()[0]).isEqualTo(0.5);

        assertCode(() -> apply(List.of(w(0, 0, 0, null)), null), ProblemCode.VALIDATION_FAILED);
        assertCode(() -> apply(List.of(w(0, 0, 0, Double.NaN)), null), ProblemCode.VALIDATION_FAILED);
        assertCode(() -> apply(List.of(w(0, 0, 0, Double.POSITIVE_INFINITY)), null), ProblemCode.VALIDATION_FAILED);
        // red when the range is compared with 1.0 instead of the clip argument
    }

    @Test
    @DisplayName("T11 no entry, a position twice or an incomplete entry give VALIDATION_FAILED")
    void apply_badRequestShape_isRefused() {
        assertCode(() -> apply(List.of(), null), ProblemCode.VALIDATION_FAILED);
        assertCode(() -> apply(null, List.of()), ProblemCode.VALIDATION_FAILED);
        assertCode(() -> apply(null, null), ProblemCode.VALIDATION_FAILED);

        assertCode(() -> apply(List.of(w(0, 1, 1, 0.5), w(0, 1, 1, 0.25)), null), ProblemCode.VALIDATION_FAILED);
        assertCode(() -> apply(null, List.of(b(0, 1, 0.5), b(0, 1, 0.25))), ProblemCode.VALIDATION_FAILED);
        // the same numbers in a weight and a bias are two different positions
        assertThat(apply(List.of(w(0, 1, 1, 0.5)), List.of(b(0, 1, 0.5))).biases().get(0)[1]).isEqualTo(0.5);

        for (WeightChangeDto incomplete : Arrays.asList(w(null, 0, 0, 0.5), w(0, null, 0, 0.5), w(0, 0, null, 0.5), null)) {
            assertCode(() -> apply(Arrays.asList(incomplete), null), ProblemCode.VALIDATION_FAILED);
        }
        for (BiasChangeDto incomplete : Arrays.asList(b(null, 0, 0.5), b(0, null, 0.5), null)) {
            assertCode(() -> apply(null, Arrays.asList(incomplete)), ProblemCode.VALIDATION_FAILED);
        }
        // red when the duplicate check is removed: the second value silently overwrites the first
    }
}
