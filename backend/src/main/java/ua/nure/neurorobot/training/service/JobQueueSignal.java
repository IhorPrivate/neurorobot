package ua.nure.neurorobot.training.service;

/** Wakes the worker pool when a job became QUEUED. */
public interface JobQueueSignal {

    /** Wakes the pool; inside a transaction only after commit, never on rollback. */
    void jobQueued();
}
