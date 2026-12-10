package ua.nure.neurorobot.auth.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.auth.dto.AdminLoginRequest;
import ua.nure.neurorobot.auth.dto.AdminMeResponse;

/**
 * Skeleton stand-in for {@link AdminAuthService} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/01-admin-auth} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubAdminAuthService implements AdminAuthService {

    @Override
    public AdminLoginResult adminLogin(AdminLoginRequest request) {
        throw new UnsupportedOperationException("AdminAuthService.adminLogin is not implemented yet (feature/01-admin-auth)");
    }

    @Override
    public String adminLogout(UUID adminId) {
        throw new UnsupportedOperationException("AdminAuthService.adminLogout is not implemented yet (feature/01-admin-auth)");
    }

    @Override
    public AdminMeResponse getAdminMe(UUID adminId) {
        throw new UnsupportedOperationException("AdminAuthService.getAdminMe is not implemented yet (feature/01-admin-auth)");
    }
}
