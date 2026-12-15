package ua.nure.neurorobot.sessions.service;

import ua.nure.neurorobot.sessions.dto.SessionStatus;

/**
 * The state the machine works on; a projection of {@code game_sessions}.
 *
 * @param status  LOBBY, ACTIVE, FINISHED or CANCELLED
 * @param stage   0 lobby, 1 and 2 levels, 3 final
 * @param paused  global pause; only possible while ACTIVE
 * @param version session version before the command
 */
public record SessionState(SessionStatus status, int stage, boolean paused, long version) {}
