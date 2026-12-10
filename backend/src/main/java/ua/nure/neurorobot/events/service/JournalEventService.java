package ua.nure.neurorobot.events.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.events.api.DomainEvent;
import ua.nure.neurorobot.events.model.GameEvent;
import ua.nure.neurorobot.events.repository.GameEventRepository;

/**
 * The journal on the table {@code game_events}. Appending joins the transaction of the caller, so an event is
 * stored exactly when the change it describes commits.
 */
@Service
public class JournalEventService implements EventService {

    private static final int MAX_LIMIT = 1000;

    private final GameEventRepository repository;
    private final JsonMapper jsonMapper;

    /**
     * @param repository database access
     * @param jsonMapper the application JSON mapper, for the payload
     */
    public JournalEventService(GameEventRepository repository, JsonMapper jsonMapper) {
        this.repository = repository;
        this.jsonMapper = jsonMapper;
    }

    @Override
    @Transactional
    public void append(DomainEvent event) {
        JournalEntry entry = JournalEntry.of(event);
        GameEvent row = new GameEvent();
        row.setSessionId(event.sessionId());
        row.setParticipantId(entry.participantId());
        row.setActor(entry.actor());
        row.setEventType(entry.eventType());
        row.setPayload(jsonMapper.writeValueAsString(event));
        row.setCreatedAt(event.occurredAt());
        repository.save(row);
    }

    @Override
    @Transactional(readOnly = true)
    public List<GameEventRecord> query(UUID sessionId, long afterId, int limit) {
        int size = Math.max(1, Math.min(limit, MAX_LIMIT));
        return repository.findStream(sessionId, afterId, PageRequest.of(0, size)).stream()
                .map(row -> new GameEventRecord(row.getId(), row.getSessionId(), row.getParticipantId(), row.getActor(),
                        row.getEventType(), row.getPayload(), row.getCreatedAt()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Long> aggregate(UUID sessionId) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (Object[] row : repository.countByType(sessionId)) {
            counts.put((String) row[0], ((Number) row[1]).longValue());
        }
        return counts;
    }
}
