package ua.nure.neurorobot.auth.service;

import java.time.Clock;
import java.util.Optional;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import ua.nure.neurorobot.auth.config.AuthProperties;
import ua.nure.neurorobot.auth.model.AdminAccount;
import ua.nure.neurorobot.auth.repository.AdminAccountRepository;
import ua.nure.neurorobot.auth.repository.AdminAuthSessionRepository;

/**
 * Creates or updates the single teacher account from configuration at start-up and deactivates every other one. A
 * changed password revokes every token of the account.
 */
@Component
public class AdminAccountBootstrap implements ApplicationRunner {

    private final AdminAccountRepository accounts;
    private final AdminAuthSessionRepository sessions;
    private final PasswordEncoder encoder;
    private final AuthProperties auth;
    private final Clock clock;

    /**
     * @param accounts admin accounts
     * @param sessions admin tokens
     * @param encoder  password encoder
     * @param auth     auth configuration (user name and password)
     * @param clock    application clock
     */
    public AdminAccountBootstrap(AdminAccountRepository accounts, AdminAuthSessionRepository sessions,
            PasswordEncoder encoder, AuthProperties auth, Clock clock) {
        this.accounts = accounts;
        this.sessions = sessions;
        this.encoder = encoder;
        this.auth = auth;
        this.clock = clock;
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String username = auth.admin().username();
        String password = auth.admin().password();
        Optional<AdminAccount> found = accounts.findByUsername(username);
        if (found.isEmpty()) {
            AdminAccount account = new AdminAccount();
            account.setUsername(username);
            account.setPasswordHash(encoder.encode(password));
            account.setCreatedAt(clock.instant());
            account.setActive(true);
            accounts.saveAndFlush(account);
        } else {
            AdminAccount account = found.get();
            boolean matches = encoder.matches(password, account.getPasswordHash());
            if (!matches || !account.isActive()) {
                if (!matches) {
                    account.setPasswordHash(encoder.encode(password));
                }
                account.setActive(true);
                accounts.saveAndFlush(account);
                if (!matches) {
                    // after the save: the bulk update clears the persistence context
                    sessions.revokeAllOfAdmin(account.getId(), clock.instant());
                }
            }
        }
        accounts.deactivateAllExcept(username);
    }
}
