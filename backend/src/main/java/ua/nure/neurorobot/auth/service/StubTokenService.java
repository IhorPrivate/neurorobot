package ua.nure.neurorobot.auth.service;

import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Skeleton stand-in for {@link TokenService} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/01-admin-auth} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubTokenService implements TokenService {

    @Override
    public String newToken() {
        throw new UnsupportedOperationException("TokenService.newToken is not implemented yet (feature/01-admin-auth)");
    }

    @Override
    public String hash(String rawToken) {
        throw new UnsupportedOperationException("TokenService.hash is not implemented yet (feature/01-admin-auth)");
    }

    @Override
    public String newRecoveryCode() {
        throw new UnsupportedOperationException("TokenService.newRecoveryCode is not implemented yet (feature/01-admin-auth)");
    }

    @Override
    public String recoveryHash(UUID sessionId, String recoveryCode) {
        throw new UnsupportedOperationException("TokenService.recoveryHash is not implemented yet (feature/01-admin-auth)");
    }

    @Override
    public String cookieHeader(Role role, String rawToken, Instant expiresAt) {
        throw new UnsupportedOperationException("TokenService.cookieHeader is not implemented yet (feature/01-admin-auth)");
    }

    @Override
    public String clearCookieHeader(Role role) {
        throw new UnsupportedOperationException("TokenService.clearCookieHeader is not implemented yet (feature/01-admin-auth)");
    }
}
