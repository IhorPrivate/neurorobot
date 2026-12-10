package ua.nure.neurorobot.events.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import ua.nure.neurorobot.events.api.DomainEvent;

/** The analytics and diagnostics journal. Payloads are the event records as JSON; they never contain secrets. */
public interface EventService {

    /** Appends one event (event_type from the table in architecture section c.6). */
    void append(DomainEvent event);

    /** Events of a session with {@code id > afterId}, ascending, at most {@code limit}. */
    List<GameEventRecord> query(UUID sessionId, long afterId, int limit);

    /** Number of events per event_type in a session. */
    Map<String, Long> aggregate(UUID sessionId);
}
