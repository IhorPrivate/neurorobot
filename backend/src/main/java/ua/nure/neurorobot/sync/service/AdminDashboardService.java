package ua.nure.neurorobot.sync.service;

import java.util.UUID;
import ua.nure.neurorobot.sync.dto.AdminDashboard;

/**
 * Assembles the teacher view of a session (route {@code getAdminDashboard}). Read-only transaction.
 * Called by the controllers of this module only. Owner: {@code feature/06-sessions}.
 */
public interface AdminDashboardService {

    /**
     * The teacher's view of a session the admin owns.
     *
     * @param adminId   the caller; must own the session
     * @param sessionId the session
     * @return the dashboard
     * @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND, FORBIDDEN
     */
    AdminDashboard getAdminDashboard(UUID adminId, UUID sessionId);
}
