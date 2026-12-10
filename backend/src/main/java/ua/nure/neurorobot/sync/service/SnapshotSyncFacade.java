package ua.nure.neurorobot.sync.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.sync.dto.AdminDashboard;
import ua.nure.neurorobot.sync.dto.PlayerSnapshot;
import ua.nure.neurorobot.sync.dto.ScreenSessionResponse;

/**
 * The port {@link SnapshotSyncService} as a facade over the three assemblers, which belong to different features
 * ({@link PlayerSnapshotService}, {@link AdminDashboardService}, {@link ScreenSessionService}). No feature needs to
 * change this class.
 */
@Service
public class SnapshotSyncFacade implements SnapshotSyncService {

    private final PlayerSnapshotService playerSnapshots;
    private final AdminDashboardService adminDashboards;
    private final ScreenSessionService screenSessions;

    /**
     * @param playerSnapshots assembler of the participant snapshot
     * @param adminDashboards assembler of the teacher view
     * @param screenSessions  assembler of the projector view
     */
    public SnapshotSyncFacade(
            PlayerSnapshotService playerSnapshots, AdminDashboardService adminDashboards, ScreenSessionService screenSessions) {
        this.playerSnapshots = playerSnapshots;
        this.adminDashboards = adminDashboards;
        this.screenSessions = screenSessions;
    }

    @Override
    public PlayerSnapshot makePlayerSnapshot(UUID participantId) {
        return playerSnapshots.getPlayerSnapshot(participantId);
    }

    @Override
    public AdminDashboard makeAdminSnapshot(UUID adminId, UUID sessionId) {
        return adminDashboards.getAdminDashboard(adminId, sessionId);
    }

    @Override
    public ScreenSessionResponse makeScreenSnapshot(UUID sessionId) {
        return screenSessions.getScreenSession(sessionId);
    }
}
