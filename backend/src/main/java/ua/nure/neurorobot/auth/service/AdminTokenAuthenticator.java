package ua.nure.neurorobot.auth.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Component;
import ua.nure.neurorobot.auth.model.AdminAccount;
import ua.nure.neurorobot.auth.model.AdminAuthSession;
import ua.nure.neurorobot.auth.repository.AdminAccountRepository;
import ua.nure.neurorobot.auth.repository.AdminAuthSessionRepository;

/** Turns the {@code nr_admin} cookie value into an {@link AdminPrincipal}. */
@Component
public class AdminTokenAuthenticator implements RoleTokenAuthenticator {

    private final AdminAuthSessionRepository sessions;
    private final AdminAccountRepository accounts;
    private final TokenService tokens;
    private final Clock clock;

    /**
     * @param sessions admin tokens
     * @param accounts admin accounts
     * @param tokens   token service (hashing)
     * @param clock    application clock
     */
    public AdminTokenAuthenticator(AdminAuthSessionRepository sessions, AdminAccountRepository accounts,
            TokenService tokens, Clock clock) {
        this.sessions = sessions;
        this.accounts = accounts;
        this.tokens = tokens;
        this.clock = clock;
    }

    /** {@inheritDoc} */
    @Override
    public Role role() {
        return Role.ADMIN;
    }

    /** {@inheritDoc} */
    @Override
    public String cookieName() {
        return "nr_admin";
    }

    /** {@inheritDoc} */
    @Override
    public Optional<NrPrincipal> authenticate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        Optional<AdminAuthSession> session = sessions.findByTokenHash(tokens.hash(rawToken))
                .filter(s -> s.getRevokedAt() == null && now.isBefore(s.getExpiresAt()));
        if (session.isEmpty()) {
            return Optional.empty();
        }
        Optional<AdminAccount> account = accounts.findById(session.get().getAdminId()).filter(AdminAccount::isActive);
        return account.map(a -> (NrPrincipal) new AdminPrincipal(a.getId(), a.getUsername()));
    }
}
