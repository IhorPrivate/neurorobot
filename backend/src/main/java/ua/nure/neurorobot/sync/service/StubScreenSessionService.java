package ua.nure.neurorobot.sync.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.sync.dto.ScreenSessionResponse;

/**
 * Skeleton stand-in for {@link ScreenSessionService} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/06-sessions} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubScreenSessionService implements ScreenSessionService {

    @Override
    public ScreenSessionResponse getScreenSession(UUID sessionId) {
        throw new UnsupportedOperationException("ScreenSessionService.getScreenSession is not implemented yet (feature/06-sessions)");
    }
}
