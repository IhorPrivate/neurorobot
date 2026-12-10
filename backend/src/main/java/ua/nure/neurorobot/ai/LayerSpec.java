package ua.nure.neurorobot.ai;

/** One layer of a dense network. */
public record LayerSpec(LayerKind kind, int units, Activation activation) {}
