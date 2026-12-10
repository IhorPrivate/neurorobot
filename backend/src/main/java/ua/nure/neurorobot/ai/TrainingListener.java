package ua.nure.neurorobot.ai;

/** Callbacks of a running job; called on the training thread, must return quickly. */
public interface TrainingListener {

    /** After every finished episode. */
    void onEpisode(EpisodeSummary summary);

    /** Every {@code checkpointEveryEpisodes} episodes and when the job stops. */
    void onCheckpoint(TrainingCheckpoint checkpoint);
}
