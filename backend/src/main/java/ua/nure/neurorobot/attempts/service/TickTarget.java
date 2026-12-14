package ua.nure.neurorobot.attempts.service;

import java.util.UUID;

/**
 * What the ticker needs to pace one run.
 *
 * @param attemptId      the RUNNING attempt
 * @param participantId  its owner
 * @param sessionId      the owner's session
 * @param modelId        the model version frozen for the attempt
 * @param tickIntervalMs pace of the level in milliseconds
 */
record TickTarget(UUID attemptId, UUID participantId, UUID sessionId, UUID modelId, int tickIntervalMs) {
}
