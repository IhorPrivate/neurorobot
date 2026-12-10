package ua.nure.neurorobot.training.dto;

import java.util.UUID;

/**
 * Payload of the realtime event {@code training.finished} (events.md section 4).
 *
 * @param participantId  owner of the job
 * @param stateVersion   participant state version after the job was finalised
 * @param job            final job (COMPLETED, FAILED or CANCELLED) without {@code episodes}
 * @param refundedAmount currency returned for a failed job, 0 otherwise
 * @param walletBalance  balance after the finalisation
 */
public record TrainingFinishedData(UUID participantId, long stateVersion, TrainingJobDto job, int refundedAmount, int walletBalance) {
}
