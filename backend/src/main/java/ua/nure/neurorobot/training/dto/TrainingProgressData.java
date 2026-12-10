package ua.nure.neurorobot.training.dto;

import java.util.UUID;

/**
 * Payload of the realtime event {@code training.progress} (events.md section 4). Does not change the
 * participant state version.
 *
 * @param participantId     owner of the job
 * @param jobId             the job
 * @param status            QUEUED, RUNNING or PAUSED
 * @param requestedEpisodes episodes the pack pays for
 * @param completedEpisodes cumulative; never decreases for a job
 * @param epsilon           exploration rate of the last finished episode, 0..1; null before the first one
 * @param window            episodes finished since the previous event; null for a status change only
 * @param summary           aggregate over all episodes done so far
 */
public record TrainingProgressData(
        UUID participantId,
        UUID jobId,
        TrainingJobStatus status,
        int requestedEpisodes,
        int completedEpisodes,
        Double epsilon,
        TrainingProgressWindow window,
        TrainingSummaryDto summary) {
}
