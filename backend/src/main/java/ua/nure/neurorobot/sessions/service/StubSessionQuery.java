package ua.nure.neurorobot.sessions.service;

import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.sessions.dto.SessionSnapshot;

/**
 * Skeleton stand-in for {@link SessionQuery} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/06-sessions} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubSessionQuery implements SessionQuery {

    @Override
    public SessionSnapshot snapshot(UUID sessionId) {
        throw new UnsupportedOperationException("SessionQuery.snapshot is not implemented yet (feature/06-sessions)");
    }

    @Override
    public Optional<SessionSnapshot> findByCode(String code) {
        return Optional.empty();
    }

    @Override
    public SessionState state(UUID sessionId) {
        throw new UnsupportedOperationException("SessionQuery.state is not implemented yet (feature/06-sessions)");
    }

    @Override
    public SessionState lockForPlayerCommand(UUID sessionId) {
        throw new UnsupportedOperationException("SessionQuery.lockForPlayerCommand is not implemented yet (feature/06-sessions)");
    }

    @Override
    public SessionTiming timing(UUID sessionId) {
        throw new UnsupportedOperationException("SessionQuery.timing is not implemented yet (feature/06-sessions)");
    }

    @Override
    public SessionWorld world(UUID sessionId) {
        throw new UnsupportedOperationException("SessionQuery.world is not implemented yet (feature/06-sessions)");
    }

    @Override
    public void requireOwnedBy(UUID adminId, UUID sessionId) {
        throw new UnsupportedOperationException("SessionQuery.requireOwnedBy is not implemented yet (feature/06-sessions)");
    }

    @Override
    public String joinUrl(String code) {
        throw new UnsupportedOperationException("SessionQuery.joinUrl is not implemented yet (feature/06-sessions)");
    }
}
