package ua.nure.neurorobot.participants.service;

import java.util.UUID;
import java.util.function.Function;

/**
 * The mutable head of a participant (participant_state, stage_progress, participants.status). The setters may
 * be called only inside {@link PlayerCommandExecutor#execute} or {@link #mutate}; they never change the version.
 */
public interface ParticipantStateService {

    /** Server-initiated change: locks like a command, runs the change, increments the version once. */
    <R> R mutate(UUID participantId, Function<PlayerContext, R> change);

    /** Makes a model version the current one. */
    void setCurrentModel(UUID participantId, UUID modelId);

    /** Records the RUNNING attempt, or clears it with null. */
    void setActiveAttempt(UUID participantId, UUID attemptId);

    /** Records the unfinished training job, or clears it with null. */
    void setActiveTraining(UUID participantId, UUID trainingJobId);

    /**
     * Adds a signed amount to the balance.
     *
     * @return the new balance
     * @throws ua.nure.neurorobot.infra.error.ApiException INSUFFICIENT_BALANCE when the result would be negative
     */
    int adjustBalance(UUID participantId, int delta);

    /**
     * Counts a scored attempt at a stage.
     *
     * @return the attempt number, 1..3
     * @throws ua.nure.neurorobot.infra.error.ApiException ATTEMPT_LIMIT_REACHED
     */
    int registerAttemptStart(UUID participantId, int stageNo);

    /** Sets the stage to WAITING and the participant status to WAITING (attempts used up, or by request). */
    void markStageWaiting(UUID participantId, int stageNo);
}
