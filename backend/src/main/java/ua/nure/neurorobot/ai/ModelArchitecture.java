package ua.nure.neurorobot.ai;

import java.util.List;

/**
 * Topology of a model. {@code layers[0]} is INPUT with one unit per observation key, the last is OUTPUT with one
 * unit per action key, anything between is DENSE. Any number of DENSE layers is supported by the engine.
 */
public record ModelArchitecture(
        int schemaVersion, List<String> observationKeys, List<String> actionKeys, List<LayerSpec> layers) {}
