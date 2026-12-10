package ua.nure.neurorobot.auth.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.nure.neurorobot.auth.AdminSessionsRevoked;
import ua.nure.neurorobot.auth.config.AuthProperties;
import ua.nure.neurorobot.auth.dto.AdminLoginRequest;
import ua.nure.neurorobot.auth.dto.AdminMeResponse;
import ua.nure.neurorobot.auth.model.AdminAccount;
import ua.nure.neurorobot.auth.model.AdminAuthSession;
import ua.nure.neurorobot.auth.repository.AdminAccountRepository;
import ua.nure.neurorobot.auth.repository.AdminAuthSessionRepository;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;

/** Real {@link AdminAuthService}: password login, token revocation and identity of the cookie. */
@Service
public class DefaultAdminAuthService implements AdminAuthService {

    private static final String INVALID = "Invalid user name or password";

    private final AdminAccountRepository accounts;
    private final AdminAuthSessionRepository sessions;
    private final TokenService tokens;
    private final PasswordEncoder encoder;
    private final AuthProperties auth;
    private final Clock clock;
    private final ApplicationEventPublisher events;
    private final String dummyHash;

    /**
     * @param accounts admin accounts
     * @param sessions admin tokens
     * @param tokens   token service
     * @param encoder  password encoder
     * @param auth     auth configuration
     * @param clock    application clock
     * @param events   publisher of {@link AdminSessionsRevoked}
     */
    public DefaultAdminAuthService(AdminAccountRepository accounts, AdminAuthSessionRepository sessions,
            TokenService tokens, PasswordEncoder encoder, AuthProperties auth, Clock clock,
            ApplicationEventPublisher events) {
        this.accounts = accounts;
        this.sessions = sessions;
        this.tokens = tokens;
        this.encoder = encoder;
        this.auth = auth;
        this.clock = clock;
        this.events = events;
        this.dummyHash = encoder.encode(tokens.newToken());
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public AdminLoginResult adminLogin(AdminLoginRequest request) {
        Optional<AdminAccount> found = accounts.findByUsername(request.username());
        if (found.isEmpty() || !found.get().isActive()) {
            encoder.matches(request.password(), dummyHash);
            throw new ApiException(ProblemCode.INVALID_CREDENTIALS, INVALID);
        }
        AdminAccount account = found.get();
        if (!encoder.matches(request.password(), account.getPasswordHash())) {
            throw new ApiException(ProblemCode.INVALID_CREDENTIALS, INVALID);
        }
        Instant now = clock.instant();
        Instant expiresAt = now.plus(auth.adminSessionTtl());
        String raw = tokens.newToken();
        AdminAuthSession session = new AdminAuthSession();
        session.setAdminId(account.getId());
        session.setTokenHash(tokens.hash(raw));
        session.setCreatedAt(now);
        session.setExpiresAt(expiresAt);
        sessions.save(session);
        return new AdminLoginResult(
                new AdminMeResponse(account.getId(), account.getUsername(), expiresAt),
                tokens.cookieHeader(Role.ADMIN, raw, expiresAt));
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public String adminLogout(UUID adminId) {
        sessions.revokeAllOfAdmin(adminId, clock.instant());
        events.publishEvent(new AdminSessionsRevoked(adminId));
        return tokens.clearCookieHeader(Role.ADMIN);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public AdminMeResponse getAdminMe(UUID adminId) {
        AdminAccount account = accounts.findById(adminId)
                .orElseThrow(() -> new ApiException(ProblemCode.UNAUTHENTICATED, "Authentication required"));
        AdminAuthSession session = sessions
                .findFirstByAdminIdAndRevokedAtIsNullAndExpiresAtAfterOrderByExpiresAtDesc(adminId, clock.instant())
                .orElseThrow(() -> new ApiException(ProblemCode.UNAUTHENTICATED, "Authentication required"));
        return new AdminMeResponse(account.getId(), account.getUsername(), session.getExpiresAt());
    }
}
