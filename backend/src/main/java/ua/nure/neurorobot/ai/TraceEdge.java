package ua.nure.neurorobot.ai;

/** One edge of a forward pass: {@code contribution = weight * input}. */
public record TraceEdge(int layer, int from, int to, double weight, double input, double contribution) {}
