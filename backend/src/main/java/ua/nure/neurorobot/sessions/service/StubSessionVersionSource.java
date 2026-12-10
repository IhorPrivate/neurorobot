package ua.nure.neurorobot.sessions.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.realtime.service.SessionVersionSource;

/**
 * Skeleton stand-in for {@link SessionVersionSource} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/06-sessions} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubSessionVersionSource implements SessionVersionSource {

    @Override
    public long currentVersion(UUID sessionId) {
        throw new UnsupportedOperationException("SessionVersionSource.currentVersion is not implemented yet (feature/06-sessions)");
    }
}
