package ua.nure.neurorobot.ai;

/**
 * Mean gradients of a batch, shaped like the network parameters.
 *
 * @param w        per weight tensor, row-major like the parameters
 * @param b        per bias vector
 * @param meanLoss mean Huber loss of the batch
 */
record Gradients(double[][] w, double[][] b, double meanLoss) {}
