package ua.nure.neurorobot.ai;

/**
 * Result of one forward pass: weighted sums {@code z} and activations {@code a} per layer ({@code z[0]} is the input
 * and {@code a[0]} its activation).
 */
record ForwardPass(double[][] z, double[][] a) {
}
