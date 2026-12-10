package ua.nure.neurorobot.realtime.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * The one JSON object every STOMP message body is (events.md section 3).
 *
 * @param id             UUID of this event; unique, used only to drop duplicates
 * @param type           event name of events.md section 4, for example {@code attempt.finished}
 * @param at             publication time of the server clock
 * @param sessionVersion {@code game_sessions.state_version} at publication
 * @param data           typed payload of the event
 * @param <T>            payload type
 */
public record EventEnvelope<T>(UUID id, String type, Instant at, long sessionVersion, T data) {
}
