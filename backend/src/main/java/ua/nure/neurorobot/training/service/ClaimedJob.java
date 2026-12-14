package ua.nure.neurorobot.training.service;

import java.util.UUID;

/**
 * A job that a worker has taken from the queue; its row is RUNNING.
 *
 * @param jobId         the job
 * @param participantId owner of the job
 * @param sessionId     session of the owner
 * @param runnable      false when the session is over or the stage is closed: the job is settled without training
 */
public record ClaimedJob(UUID jobId, UUID participantId, UUID sessionId, boolean runnable) {
}
