package ua.nure.neurorobot.training.repository;

import java.util.UUID;

/**
 * A QUEUED job in claim order: the job and its owner.
 *
 * @param id            the job
 * @param participantId the owner
 */
public record QueuedJobRef(UUID id, UUID participantId) {}
