package ua.nure.neurorobot.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import ua.nure.neurorobot.auth.config.AuthProperties;
import ua.nure.neurorobot.auth.dto.AdminLoginRequest;
import ua.nure.neurorobot.auth.dto.AdminMeResponse;
import ua.nure.neurorobot.auth.model.AdminAccount;
import ua.nure.neurorobot.auth.model.AdminAuthSession;
import ua.nure.neurorobot.auth.repository.AdminAccountRepository;
import ua.nure.neurorobot.auth.repository.AdminAuthSessionRepository;
import ua.nure.neurorobot.infra.config.NeurorobotProperties;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;

class DefaultAdminAuthServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    private static final Duration TTL = Duration.ofHours(12);
    private static final String PASSWORD = "correct-password";

    /** The real encoder, counting the calls of {@code matches}. */
    private static final class CountingEncoder implements PasswordEncoder {
        private final PasswordEncoder delegate = PasswordEncoderFactories.createDelegatingPasswordEncoder();
        final AtomicInteger matchCalls = new AtomicInteger();

        @Override
        public String encode(CharSequence rawPassword) {
            return delegate.encode(rawPassword);
        }

        @Override
        public boolean matches(CharSequence rawPassword, String encodedPassword) {
            matchCalls.incrementAndGet();
            return delegate.matches(rawPassword, encodedPassword);
        }
    }

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final AdminAccountRepository accounts = mock(AdminAccountRepository.class);
    private final AdminAuthSessionRepository sessions = mock(AdminAuthSessionRepository.class);
    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    private final CountingEncoder encoder = new CountingEncoder();
    private final AuthProperties auth = new AuthProperties(new AuthProperties.Admin("teacher", PASSWORD), TTL,
            "unit-test-pepper-0123456789abcdef0123");
    private final TokenService tokens = new DefaultTokenService(auth, new NeurorobotProperties("http://localhost:5173",
            new NeurorobotProperties.Docs(false),
            new NeurorobotProperties.Web(true, 65536),
            new NeurorobotProperties.Limits(40, 200, Duration.ofHours(4), Duration.ofMinutes(30), Duration.ofSeconds(45)),
            new NeurorobotProperties.RateLimits(5, 10, 5, 30, 120, 30),
            new NeurorobotProperties.Purge(Duration.ofMinutes(10), Duration.ofHours(24))), clock);
    private final DefaultAdminAuthService service = new DefaultAdminAuthService(accounts, sessions, tokens, encoder, auth, clock, publisher);

    private AdminAccount account(boolean active) {
        AdminAccount account = new AdminAccount();
        ReflectionTestUtils.setField(account, "id", UUID.randomUUID());
        account.setUsername("teacher");
        account.setPasswordHash(encoder.encode(PASSWORD));
        account.setActive(active);
        account.setCreatedAt(NOW);
        return account;
    }

    private static ApiException failure(Runnable call) {
        try {
            call.run();
        } catch (ApiException e) {
            return e;
        }
        throw new AssertionError("expected an ApiException");
    }

    private static AdminAuthSession session(Instant expiresAt) {
        AdminAuthSession session = new AdminAuthSession();
        session.setExpiresAt(expiresAt);
        return session;
    }

    // red when: the raw token is stored instead of its hash, or createdAt/expiresAt are not now and now + ttl
    @Test
    void U08_adminLogin_validCredentials_storesOnlyTheHashAndReturnsTheExpiry() {
        AdminAccount account = account(true);
        when(accounts.findByUsername("teacher")).thenReturn(Optional.of(account));
        when(sessions.save(any(AdminAuthSession.class))).thenAnswer(call -> call.getArgument(0));

        AdminLoginResult result = service.adminLogin(new AdminLoginRequest("teacher", PASSWORD));

        ArgumentCaptor<AdminAuthSession> saved = ArgumentCaptor.forClass(AdminAuthSession.class);
        verify(sessions).save(saved.capture());
        String cookieValue = result.setCookie().substring("nr_admin=".length(), result.setCookie().indexOf(';'));
        assertThat(cookieValue).isNotBlank();
        assertThat(saved.getValue().getTokenHash()).isEqualTo(tokens.hash(cookieValue)).isNotEqualTo(cookieValue);
        assertThat(saved.getValue().getAdminId()).isEqualTo(account.getId());
        assertThat(saved.getValue().getCreatedAt()).isEqualTo(NOW);
        assertThat(saved.getValue().getExpiresAt()).isEqualTo(NOW.plus(TTL));
        assertThat(result.admin()).isEqualTo(new AdminMeResponse(account.getId(), "teacher", NOW.plus(TTL)));
    }

    // red when: an unknown user returns before the password check (timing), or the three failures differ in code or detail
    @Test
    void U09_adminLogin_wrongPasswordUnknownUserInactiveAccount_failIdentically() {
        when(accounts.findByUsername("teacher")).thenReturn(Optional.of(account(true)));
        when(accounts.findByUsername("nobody")).thenReturn(Optional.empty());
        when(accounts.findByUsername("retired")).thenReturn(Optional.of(account(false)));

        int before = encoder.matchCalls.get();
        ApiException wrong = failure(() -> service.adminLogin(new AdminLoginRequest("teacher", "wrong-password")));
        ApiException unknown = failure(() -> service.adminLogin(new AdminLoginRequest("nobody", "wrong-password")));
        int afterUnknown = encoder.matchCalls.get();
        ApiException inactive = failure(() -> service.adminLogin(new AdminLoginRequest("retired", PASSWORD)));

        assertThat(wrong).isNotNull();
        assertThat(unknown).isNotNull();
        assertThat(inactive).isNotNull();
        assertThat(wrong.code()).isEqualTo(ProblemCode.INVALID_CREDENTIALS);
        assertThat(unknown.code()).isEqualTo(ProblemCode.INVALID_CREDENTIALS);
        assertThat(inactive.code()).isEqualTo(ProblemCode.INVALID_CREDENTIALS);
        assertThat(unknown.getMessage()).isEqualTo(wrong.getMessage());
        assertThat(inactive.getMessage()).isEqualTo(wrong.getMessage());
        assertThat(afterUnknown - before).as("matches calls for the wrong password and the unknown user").isEqualTo(2);
        assertThat(encoder.matchCalls.get() - afterUnknown).as("matches calls for the inactive account").isEqualTo(1);
        verifyNoMoreInteractions(sessions);
    }

    // red when: the revoke call is skipped or uses another admin id or time, or the clearing cookie is not returned
    @Test
    void U10_adminLogout_revokesEveryTokenAndReturnsTheClearingCookie() {
        UUID adminId = UUID.randomUUID();

        String header = service.adminLogout(adminId);

        verify(sessions).revokeAllOfAdmin(adminId, NOW);
        assertThat(header).startsWith("nr_admin=;").contains("Max-Age=0");
    }

    // red when: me answers without a valid session or account, or returns another expiry than the latest valid session's
    @Test
    void U11_getAdminMe_returnsTheLatestSessionExpiryAndRejectsMissingSessionOrAccount() {
        AdminAccount account = account(true);
        UUID id = account.getId();
        Instant expiry = NOW.plusSeconds(3600);
        when(accounts.findById(id)).thenReturn(Optional.of(account));
        when(sessions.findFirstByAdminIdAndRevokedAtIsNullAndExpiresAtAfterOrderByExpiresAtDesc(id, NOW))
                .thenReturn(Optional.of(session(expiry)));

        assertThat(service.getAdminMe(id)).isEqualTo(new AdminMeResponse(id, "teacher", expiry));

        when(sessions.findFirstByAdminIdAndRevokedAtIsNullAndExpiresAtAfterOrderByExpiresAtDesc(id, NOW)).thenReturn(Optional.empty());
        ApiException noSession = failure(() -> service.getAdminMe(id));
        UUID unknownId = UUID.randomUUID();
        when(accounts.findById(unknownId)).thenReturn(Optional.empty());
        ApiException noAccount = failure(() -> service.getAdminMe(unknownId));

        assertThat(noSession).isNotNull();
        assertThat(noSession.code()).isEqualTo(ProblemCode.UNAUTHENTICATED);
        assertThat(noAccount).isNotNull();
        assertThat(noAccount.code()).isEqualTo(ProblemCode.UNAUTHENTICATED);
    }

    // red when: the event is not published, is published twice, carries another id, or is published before the revoke
    @Test
    void U14_adminLogout_publishesOneAdminSessionsRevokedAfterTheRevoke() {
        UUID adminId = UUID.randomUUID();

        service.adminLogout(adminId);

        InOrder order = inOrder(sessions, publisher);
        order.verify(sessions).revokeAllOfAdmin(adminId, NOW);
        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        order.verify(publisher).publishEvent(event.capture());
        assertThat(event.getValue()).isEqualTo(new AdminSessionsRevoked(adminId));
        verifyNoMoreInteractions(publisher);
    }
}
