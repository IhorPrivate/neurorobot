package ua.nure.neurorobot.realtime.service;

import java.util.Set;
import java.util.UUID;

/**
 * One event to publish.
 *
 * @param sessionId     session the event belongs to
 * @param audiences     where it goes; PLAYER requires {@code participantId}
 * @param participantId addressee of a PLAYER message, otherwise null
 * @param type          event name of events.md, for example {@code attempt.finished}
 * @param data          the {@code data} record of events.md; serialised with the application ObjectMapper
 */
public record RealtimeMessage(UUID sessionId, Set<Audience> audiences, UUID participantId, String type, Object data) {}
