package ua.nure.neurorobot.sync.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.sync.dto.AdminDashboard;

/**
 * Skeleton stand-in for {@link AdminDashboardService} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/06-sessions} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubAdminDashboardService implements AdminDashboardService {

    @Override
    public AdminDashboard getAdminDashboard(UUID adminId, UUID sessionId) {
        throw new UnsupportedOperationException("AdminDashboardService.getAdminDashboard is not implemented yet (feature/06-sessions)");
    }
}
