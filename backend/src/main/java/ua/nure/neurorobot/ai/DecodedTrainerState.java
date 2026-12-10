package ua.nure.neurorobot.ai;

/**
 * Trainer state read back from a checkpoint.
 *
 * @param target    target network
 * @param replay    replay buffer
 * @param stepCount environment steps taken so far
 */
record DecodedTrainerState(NetworkParams target, ReplayBuffer replay, long stepCount) {}
