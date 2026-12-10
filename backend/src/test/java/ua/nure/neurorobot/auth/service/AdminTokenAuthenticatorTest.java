package ua.nure.neurorobot.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import ua.nure.neurorobot.auth.model.AdminAccount;
import ua.nure.neurorobot.auth.model.AdminAuthSession;
import ua.nure.neurorobot.auth.repository.AdminAccountRepository;
import ua.nure.neurorobot.auth.repository.AdminAuthSessionRepository;

class AdminTokenAuthenticatorTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    private static final String RAW = "raw-admin-token";
    private static final String HASH = "hash-of-raw-admin-token";

    private final AdminAuthSessionRepository sessions = mock(AdminAuthSessionRepository.class);
    private final AdminAccountRepository accounts = mock(AdminAccountRepository.class);
    private final TokenService tokens = mock(TokenService.class);
    private final AdminTokenAuthenticator authenticator =
            new AdminTokenAuthenticator(sessions, accounts, tokens, Clock.fixed(NOW, ZoneOffset.UTC));

    private AdminAccount account(UUID id, boolean active) {
        AdminAccount account = new AdminAccount();
        ReflectionTestUtils.setField(account, "id", id);
        account.setUsername("teacher");
        account.setActive(active);
        when(accounts.findById(id)).thenReturn(Optional.of(account));
        return account;
    }

    private void storedSession(UUID adminId, Instant expiresAt, Instant revokedAt) {
        AdminAuthSession session = new AdminAuthSession();
        session.setAdminId(adminId);
        session.setTokenHash(HASH);
        session.setExpiresAt(expiresAt);
        session.setRevokedAt(revokedAt);
        when(sessions.findByTokenHash(HASH)).thenReturn(Optional.of(session));
    }

    // red when: the boundary expiresAt == now is accepted (!now.isAfter), a revoked or inactive token passes,
    // a blank value reaches the repositories, or role() / cookieName() change
    @Test
    void U12_authenticate_acceptsOnlyAnUnexpiredUnrevokedTokenOfAnActiveAdmin() {
        when(tokens.hash(RAW)).thenReturn(HASH);
        UUID adminId = UUID.randomUUID();

        assertThat(authenticator.authenticate(null)).isEmpty();
        assertThat(authenticator.authenticate("")).isEmpty();
        assertThat(authenticator.authenticate("   ")).isEmpty();
        verifyNoInteractions(sessions, accounts);

        assertThat(authenticator.authenticate(RAW)).as("unknown token").isEmpty();

        account(adminId, true);
        storedSession(adminId, NOW.plusSeconds(1), null);
        assertThat(authenticator.authenticate(RAW)).as("valid").contains(new AdminPrincipal(adminId, "teacher"));

        storedSession(adminId, NOW, null);
        assertThat(authenticator.authenticate(RAW)).as("expiresAt equals now").isEmpty();

        storedSession(adminId, NOW.plusSeconds(3600), NOW.minusSeconds(1));
        assertThat(authenticator.authenticate(RAW)).as("revoked").isEmpty();

        UUID inactiveId = UUID.randomUUID();
        account(inactiveId, false);
        storedSession(inactiveId, NOW.plusSeconds(3600), null);
        assertThat(authenticator.authenticate(RAW)).as("inactive account").isEmpty();

        assertThat(authenticator.role()).isEqualTo(Role.ADMIN);
        assertThat(authenticator.cookieName()).isEqualTo("nr_admin");
    }
}
