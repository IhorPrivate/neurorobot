package ua.nure.neurorobot.participants.service;

/**
 * Result of the pipeline.
 *
 * @param status   HTTP status to answer with
 * @param body     response DTO (fresh or stored)
 * @param replayed true when a stored receipt was returned; the controller then adds {@code Idempotent-Replay: true}
 */
public record CommandOutcome<R>(int status, R body, boolean replayed) {}
