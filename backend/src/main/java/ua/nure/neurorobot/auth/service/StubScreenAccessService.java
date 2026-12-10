package ua.nure.neurorobot.auth.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.auth.dto.ScreenAccessRequest;

/**
 * Skeleton stand-in for {@link ScreenAccessService} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/06-sessions} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubScreenAccessService implements ScreenAccessService {

    @Override
    public ScreenAccessResult openScreenAccess(UUID sessionId, ScreenAccessRequest request) {
        throw new UnsupportedOperationException("ScreenAccessService.openScreenAccess is not implemented yet (feature/06-sessions)");
    }
}
