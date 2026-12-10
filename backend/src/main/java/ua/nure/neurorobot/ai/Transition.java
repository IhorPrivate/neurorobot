package ua.nure.neurorobot.ai;

/**
 * One experience of the agent: the features seen, the action index taken, the reward, the features after the
 * step and whether the episode ended for a reason other than the tick limit.
 *
 * @param state     features before the step
 * @param action    index into the action keys of the architecture
 * @param reward    reward of the step
 * @param nextState features after the step
 * @param terminal  true when no future value follows the step
 */
record Transition(double[] state, int action, double reward, double[] nextState, boolean terminal) {}
