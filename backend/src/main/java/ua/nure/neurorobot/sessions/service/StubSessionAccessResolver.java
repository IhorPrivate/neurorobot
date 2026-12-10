package ua.nure.neurorobot.sessions.service;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.auth.service.SessionAccessResolver;

/**
 * Skeleton stand-in for {@link SessionAccessResolver} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/06-sessions} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubSessionAccessResolver implements SessionAccessResolver {

    @Override
    public Optional<UUID> sessionIdForScreenToken(String tokenHash) {
        return Optional.empty();
    }

    @Override
    public boolean isAdminOfSession(UUID adminId, UUID sessionId) {
        throw new UnsupportedOperationException("SessionAccessResolver.isAdminOfSession is not implemented yet (feature/06-sessions)");
    }

    @Override
    public Optional<Instant> sessionExpiresAt(UUID sessionId) {
        return Optional.empty();
    }
}
