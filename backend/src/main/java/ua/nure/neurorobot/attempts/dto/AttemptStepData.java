package ua.nure.neurorobot.attempts.dto;

import java.util.UUID;

/**
 * Payload of the realtime event {@code attempt.step} (events.md section 4). Does not change the participant
 * state version.
 *
 * @param participantId owner of the attempt
 * @param attemptId     the attempt
 * @param stageNo       its stage
 * @param attemptNo     its number, 1..3
 * @param step          the recorded tick
 */
public record AttemptStepData(UUID participantId, UUID attemptId, int stageNo, int attemptNo, AttemptStepDto step) {
}
