package ua.nure.neurorobot.sessions.service;

import java.time.Instant;

/**
 * Time facts of a session; a projection of {@code game_sessions}.
 *
 * @param startedAt      when stage 1 was started, null in LOBBY
 * @param endedAt        when the session was finished or cancelled, null before
 * @param paused         a pause is running
 * @param pauseStartedAt start of the running pause, null when not paused
 * @param pauseTotalMs   sum of all finished pauses
 */
public record SessionTiming(Instant startedAt, Instant endedAt, boolean paused, Instant pauseStartedAt, long pauseTotalMs) {}
