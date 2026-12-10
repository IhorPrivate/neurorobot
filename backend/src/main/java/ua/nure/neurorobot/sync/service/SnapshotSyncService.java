package ua.nure.neurorobot.sync.service;

import java.util.UUID;
import ua.nure.neurorobot.sync.dto.AdminDashboard;
import ua.nure.neurorobot.sync.dto.PlayerSnapshot;
import ua.nure.neurorobot.sync.dto.ScreenSessionResponse;

/** Assembles authoritative snapshots from the query ports of the other modules. Read-only transactions. */
public interface SnapshotSyncService {

    /** Everything a participant's client needs after a reconnect. */
    PlayerSnapshot makePlayerSnapshot(UUID participantId);

    /** The teacher's view of a session the admin owns. */
    AdminDashboard makeAdminSnapshot(UUID adminId, UUID sessionId);

    /** The projector's view of a session. */
    ScreenSessionResponse makeScreenSnapshot(UUID sessionId);
}
