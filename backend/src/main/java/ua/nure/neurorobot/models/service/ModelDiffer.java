package ua.nure.neurorobot.models.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.ai.ParameterTensor;
import ua.nure.neurorobot.models.dto.BiasDiffDto;
import ua.nure.neurorobot.models.dto.ModelDiffResponse;
import ua.nure.neurorobot.models.dto.WeightDiffDto;

/** Compares two model versions weight by weight. */
final class ModelDiffer {

    private ModelDiffer() {
    }

    /**
     * Diff of {@code to} against {@code from}. Comparable only when observation keys, action keys and layers are equal;
     * otherwise both lists are empty and {@code changedCount} is 0.
     */
    static ModelDiffResponse diff(ModelSnapshot from, ModelSnapshot to) {
        boolean comparable = sameShape(from.architecture(), to.architecture());
        List<WeightDiffDto> weights = new ArrayList<>();
        List<BiasDiffDto> biases = new ArrayList<>();
        int changed = 0;
        if (comparable) {
            ModelParameters a = from.parameters();
            ModelParameters b = to.parameters();
            for (int layer = 0; layer < b.weights().size(); layer++) {
                ParameterTensor before = a.weights().get(layer);
                ParameterTensor after = b.weights().get(layer);
                for (int row = 0; row < after.rows(); row++) {
                    for (int col = 0; col < after.cols(); col++) {
                        double x = before.values()[row * before.cols() + col];
                        double y = after.values()[row * after.cols() + col];
                        double delta = delta(x, y);
                        if (delta != 0) {
                            changed++;
                        }
                        weights.add(new WeightDiffDto(layer, row, col, x, y, delta));
                    }
                }
            }
            for (int layer = 0; layer < b.biases().size(); layer++) {
                double[] before = a.biases().get(layer);
                double[] after = b.biases().get(layer);
                for (int index = 0; index < after.length; index++) {
                    double delta = delta(before[index], after[index]);
                    if (delta != 0) {
                        changed++;
                    }
                    biases.add(new BiasDiffDto(layer, index, before[index], after[index], delta));
                }
            }
        }
        return new ModelDiffResponse(from.id(), from.revision(), to.id(), to.revision(), comparable, changed,
                List.copyOf(weights), List.copyOf(biases));
    }

    /**
     * {@code after - before} computed on the shortest decimal form of each value, so grid weights give the step exactly
     * (0.15 - 0.1 is 0.05, not 0.04999999999999999) and off-grid trained weights keep every digit. Zero exactly when the
     * two values are equal.
     */
    static double delta(double before, double after) {
        return BigDecimal.valueOf(after).subtract(BigDecimal.valueOf(before)).doubleValue();
    }

    private static boolean sameShape(ModelArchitecture a, ModelArchitecture b) {
        return a.observationKeys().equals(b.observationKeys())
                && a.actionKeys().equals(b.actionKeys())
                && a.layers().equals(b.layers());
    }
}
