package ua.nure.neurorobot.training.service;

/** Failure of one {@code train} call, as the runner saw it. */
public enum TrainError {
    /** The call returned normally. */
    NONE,
    /** A parameter or a reward became NaN or infinite. */
    NON_FINITE,
    /** Any other failure. */
    INTERNAL
}
