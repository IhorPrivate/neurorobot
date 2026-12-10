package ua.nure.neurorobot.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import ua.nure.neurorobot.auth.config.AuthProperties;
import ua.nure.neurorobot.auth.model.AdminAccount;
import ua.nure.neurorobot.auth.repository.AdminAccountRepository;
import ua.nure.neurorobot.auth.repository.AdminAuthSessionRepository;

class AdminAccountBootstrapTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    private static final String USERNAME = "teacher";
    private static final String PASSWORD = "configured-password";

    private final AdminAccountRepository accounts = mock(AdminAccountRepository.class);
    private final AdminAuthSessionRepository sessions = mock(AdminAuthSessionRepository.class);
    private final PasswordEncoder encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
    private final AdminAccountBootstrap bootstrap = new AdminAccountBootstrap(accounts, sessions, encoder,
            new AuthProperties(new AuthProperties.Admin(USERNAME, PASSWORD), Duration.ofHours(12), "unit-test-pepper-0123456789abcdef0123"),
            Clock.fixed(NOW, ZoneOffset.UTC));

    private AdminAccount existing(String password, boolean active) {
        AdminAccount account = new AdminAccount();
        account.setUsername(USERNAME);
        account.setPasswordHash(encoder.encode(password));
        account.setActive(active);
        account.setCreatedAt(NOW.minusSeconds(86400));
        when(accounts.findByUsername(USERNAME)).thenReturn(Optional.of(account));
        return account;
    }

    // red when: the account is not created, is stored with a plain hash, or has no createdAt or is inactive; or the
    // rehash branch is skipped for a changed password; or an inactive account stays inactive; or the other
    // accounts are not deactivated
    @Test
    void U13_run_createsRehashesActivatesAndDeactivatesTheOthers() {
        // absent: a new active account with a {bcrypt} hash of the configured password
        when(accounts.findByUsername(USERNAME)).thenReturn(Optional.empty());
        bootstrap.run(null);
        ArgumentCaptor<AdminAccount> created = ArgumentCaptor.forClass(AdminAccount.class);
        verify(accounts).saveAndFlush(created.capture());
        assertThat(created.getValue().getUsername()).isEqualTo(USERNAME);
        assertThat(created.getValue().isActive()).isTrue();
        assertThat(created.getValue().getCreatedAt()).isEqualTo(NOW);
        assertThat(created.getValue().getPasswordHash()).startsWith("{bcrypt}");
        assertThat(encoder.matches(PASSWORD, created.getValue().getPasswordHash())).isTrue();
        verify(accounts, times(1)).deactivateAllExcept(USERNAME);

        // present with another password: the hash is replaced
        AdminAccount stale = existing("old-password-1", true);
        String oldHash = stale.getPasswordHash();
        bootstrap.run(null);
        verify(accounts, times(2)).saveAndFlush(any(AdminAccount.class));
        assertThat(stale.getPasswordHash()).isNotEqualTo(oldHash);
        assertThat(encoder.matches(PASSWORD, stale.getPasswordHash())).isTrue();
        verify(accounts, times(2)).deactivateAllExcept(USERNAME);

        // present, matching and active: no save at all
        AdminAccount same = existing(PASSWORD, true);
        String sameHash = same.getPasswordHash();
        bootstrap.run(null);
        verify(accounts, times(2)).saveAndFlush(any(AdminAccount.class));
        assertThat(same.getPasswordHash()).isEqualTo(sameHash);
        assertThat(same.isActive()).isTrue();
        verify(accounts, times(3)).deactivateAllExcept(USERNAME);

        // present but inactive: activated
        AdminAccount retired = existing(PASSWORD, false);
        bootstrap.run(null);
        verify(accounts, times(3)).saveAndFlush(any(AdminAccount.class));
        assertThat(retired.isActive()).isTrue();
        verify(accounts, times(4)).deactivateAllExcept(USERNAME);
    }

    // red when: the rehash branch does not revoke the tokens of the account, or a run without a password change revokes them
    @Test
    void U16_run_changedPassword_revokesEveryTokenOfTheAccount() {
        existing(PASSWORD, false);
        bootstrap.run(null);
        verify(sessions, never()).revokeAllOfAdmin(any(), any());

        AdminAccount stale = existing("old-password-1", true);
        bootstrap.run(null);
        // the account of the mock has no generated id: the call must carry exactly that account's id and the clock's now
        verify(sessions, times(1)).revokeAllOfAdmin(stale.getId(), NOW);
        verify(sessions, times(1)).revokeAllOfAdmin(any(), any());
    }
}
