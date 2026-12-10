package ua.nure.neurorobot.sync.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.sync.dto.PlayerSnapshot;

/**
 * Skeleton stand-in for {@link PlayerSnapshotService} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/07-participants} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubPlayerSnapshotService implements PlayerSnapshotService {

    @Override
    public PlayerSnapshot getPlayerSnapshot(UUID participantId) {
        throw new UnsupportedOperationException("PlayerSnapshotService.getPlayerSnapshot is not implemented yet (feature/07-participants)");
    }
}
