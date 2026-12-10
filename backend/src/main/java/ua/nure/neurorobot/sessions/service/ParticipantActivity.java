package ua.nure.neurorobot.sessions.service;

import ua.nure.neurorobot.sessions.dto.StageStatus;

/**
 * What a guard needs to know about one participant; a projection of {@code participant_state} and
 * {@code stage_progress} for the participant's current stage, plus two facts of the level definition.
 *
 * @param stage                  the participant's current stage
 * @param stageStatus            status of that stage for the participant
 * @param attemptsUsed           scored attempts already started at that stage
 * @param maxAttempts            the level's limit
 * @param attemptRunning         a scored attempt is RUNNING
 * @param trainingActive         a training job is QUEUED, RUNNING or PAUSED
 * @param hasModel               a current model exists
 * @param weightsEditableAtStage the level has at least one editable weight selector
 */
public record ParticipantActivity(
        int stage,
        StageStatus stageStatus,
        int attemptsUsed,
        int maxAttempts,
        boolean attemptRunning,
        boolean trainingActive,
        boolean hasModel,
        boolean weightsEditableAtStage) {}
