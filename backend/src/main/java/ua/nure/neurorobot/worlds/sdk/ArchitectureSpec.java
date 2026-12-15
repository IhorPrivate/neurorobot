package ua.nure.neurorobot.worlds.sdk;

import java.util.List;

/**
 * A topology a player may ask for: which inputs the model reads and its hidden layers.
 *
 * @param observationKeys  ordered subset of the manifest's observation keys
 * @param hiddenLayerSizes neurons per hidden layer, empty for a direct input-to-output model
 */
public record ArchitectureSpec(List<String> observationKeys, List<Integer> hiddenLayerSizes) {}
