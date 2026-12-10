package ua.nure.neurorobot.sync.service;

import java.util.UUID;
import ua.nure.neurorobot.sync.dto.PlayerSnapshot;

/**
 * Assembles the authoritative snapshot of a participant (route {@code getPlayerSnapshot}). Read-only transaction.
 * Called by the controllers of this module only. Owner: {@code feature/07-participants}.
 */
public interface PlayerSnapshotService {

    /**
     * Everything a participant's client needs after a reconnect.
     *
     * @param participantId the caller
     * @return the snapshot
     */
    PlayerSnapshot getPlayerSnapshot(UUID participantId);
}
