package ua.nure.neurorobot.models.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.ai.ParameterTensor;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.models.dto.BiasChangeDto;
import ua.nure.neurorobot.models.dto.WeightChangeDto;

/** Applies a manual weight edit to a copy of the parameters, entry by entry, with the checks of the level. */
final class WeightPatcher {

    private static final double GRID_TOLERANCE = 1e-6;

    private WeightPatcher() {
    }

    /**
     * Returns a deep copy of {@code current} with the changes applied; {@code current} is never mutated.
     * Per entry: index, then selector, then value (inside {@code [-clip, clip]} and on the {@code step} grid).
     *
     * @throws ApiException WEIGHT_INDEX_OUT_OF_RANGE, WEIGHT_NOT_EDITABLE or VALIDATION_FAILED (no entry, a
     *                      position twice, or a bad value)
     */
    static ModelParameters apply(ModelParameters current, @Nullable List<WeightChangeDto> changes,
                                 @Nullable List<BiasChangeDto> biasChanges, List<String> selectors,
                                 double clip, double step) {
        List<WeightChangeDto> weightEntries = changes == null ? List.of() : changes;
        List<BiasChangeDto> biasEntries = biasChanges == null ? List.of() : biasChanges;
        if (weightEntries.isEmpty() && biasEntries.isEmpty()) {
            throw invalid("at least one change is required");
        }
        List<ParameterTensor> weights = new ArrayList<>();
        for (ParameterTensor t : current.weights()) {
            weights.add(new ParameterTensor(t.rows(), t.cols(), t.values().clone()));
        }
        List<double[]> biases = new ArrayList<>();
        for (double[] b : current.biases()) {
            biases.add(b.clone());
        }
        Set<String> seen = new HashSet<>();
        for (WeightChangeDto c : weightEntries) {
            if (c == null || c.layer() == null || c.to() == null || c.from() == null) {
                throw invalid("a weight change is incomplete");
            }
            int layer = c.layer();
            int to = c.to();
            int from = c.from();
            if (layer < 0 || layer >= weights.size()) {
                throw outOfRange();
            }
            ParameterTensor t = weights.get(layer);
            if (to < 0 || to >= t.rows() || from < 0 || from >= t.cols()) {
                throw outOfRange();
            }
            if (!WeightSelectors.weightEditable(selectors, layer, to, from)) {
                throw notEditable();
            }
            double stored = checkedValue(c.value(), clip, step);
            if (!seen.add("w:" + layer + ":" + to + ":" + from)) {
                throw invalid("the same weight is changed twice");
            }
            t.values()[to * t.cols() + from] = stored;
        }
        for (BiasChangeDto c : biasEntries) {
            if (c == null || c.layer() == null || c.index() == null) {
                throw invalid("a bias change is incomplete");
            }
            int layer = c.layer();
            int index = c.index();
            if (layer < 0 || layer >= biases.size()) {
                throw outOfRange();
            }
            double[] b = biases.get(layer);
            if (index < 0 || index >= b.length) {
                throw outOfRange();
            }
            if (!WeightSelectors.biasEditable(selectors, layer, index)) {
                throw notEditable();
            }
            double stored = checkedValue(c.value(), clip, step);
            if (!seen.add("b:" + layer + ":" + index)) {
                throw invalid("the same bias is changed twice");
            }
            b[index] = stored;
        }
        return new ModelParameters(current.schemaVersion(), List.copyOf(weights), List.copyOf(biases));
    }

    private static double checkedValue(@Nullable Double value, double clip, double step) {
        if (value == null || !Double.isFinite(value) || Math.abs(value) > clip) {
            throw invalid("the value is outside the allowed range");
        }
        double steps = value / step;
        if (!(Math.abs(steps - Math.round(steps)) <= GRID_TOLERANCE)) {
            throw invalid("the value is not a multiple of the weight step");
        }
        return BigDecimal.valueOf(Math.round(steps)).multiply(BigDecimal.valueOf(step)).doubleValue();
    }

    private static ApiException invalid(String detail) {
        return new ApiException(ProblemCode.VALIDATION_FAILED, detail);
    }

    private static ApiException outOfRange() {
        return new ApiException(ProblemCode.WEIGHT_INDEX_OUT_OF_RANGE, "the weight or bias index does not exist");
    }

    private static ApiException notEditable() {
        return new ApiException(ProblemCode.WEIGHT_NOT_EDITABLE, "this weight or bias cannot be edited on this level");
    }
}
