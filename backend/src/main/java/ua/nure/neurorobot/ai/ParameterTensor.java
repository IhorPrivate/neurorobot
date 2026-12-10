package ua.nure.neurorobot.ai;

/** Weights between two neighbouring layers, row-major: {@code values[to * cols + from]}. */
public record ParameterTensor(int rows, int cols, double[] values) {}
