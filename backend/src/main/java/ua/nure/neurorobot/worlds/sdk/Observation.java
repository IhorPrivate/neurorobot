package ua.nure.neurorobot.worlds.sdk;

import java.util.List;

/**
 * What the sensors report in a state.
 *
 * @param keys          all observation keys of the manifest, in manifest order
 * @param featureValues one value per key
 */
public record Observation(List<String> keys, double[] featureValues) {

    /** Values for the given keys, in the given order: the input vector of a model that reads {@code wantedKeys}. */
    public double[] select(List<String> wantedKeys) {
        double[] selected = new double[wantedKeys.size()];
        for (int i = 0; i < selected.length; i++) {
            selected[i] = featureValues[keys.indexOf(wantedKeys.get(i))];
        }
        return selected;
    }
}
