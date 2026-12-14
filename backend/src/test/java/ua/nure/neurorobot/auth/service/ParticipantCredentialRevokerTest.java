package ua.nure.neurorobot.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import ua.nure.neurorobot.auth.repository.ParticipantCredentialRepository;
import ua.nure.neurorobot.events.api.SessionCancelled;

/** Row U39: a cancelled session loses its participant credentials; the authenticator serves the player cookie. */
class ParticipantCredentialRevokerTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");

    @Test
    @DisplayName("U39 the revoker revokes the session on SessionCancelled (AFTER_COMMIT, REQUIRES_NEW); the authenticator reads nr_player for the PARTICIPANT role and delegates")
    void u39_cancelRevokesTheSession_andTheAuthenticatorDelegates() {
        // red when the revoker listens to SessionFinished instead of SessionCancelled
        ParticipantAuthService auth = mock(ParticipantAuthService.class);
        ParticipantCredentialRevoker revoker = new ParticipantCredentialRevoker(auth);
        UUID sessionId = UUID.randomUUID();

        revoker.onSessionCancelled(new SessionCancelled(sessionId, UUID.randomUUID(), 5L, 1, NOW));

        verify(auth).revokeSession(sessionId);
        Method[] listeners = Arrays.stream(ParticipantCredentialRevoker.class.getDeclaredMethods())
                .filter(method -> method.isAnnotationPresent(TransactionalEventListener.class)).toArray(Method[]::new);
        assertThat(listeners).hasSize(1);
        assertThat(listeners[0].getParameterTypes()).containsExactly(SessionCancelled.class);
        assertThat(listeners[0].getAnnotation(TransactionalEventListener.class).phase()).isEqualTo(TransactionPhase.AFTER_COMMIT);
        assertThat(listeners[0].getAnnotation(Transactional.class).propagation()).isEqualTo(Propagation.REQUIRES_NEW);

        ParticipantCredentialRepository credentials = mock(ParticipantCredentialRepository.class);
        DefaultParticipantAuthService real = new DefaultParticipantAuthService(credentials, mock(TokenService.class),
                Clock.fixed(NOW, ZoneOffset.UTC));
        real.revokeSession(sessionId);
        verify(credentials).revokeAllOfSession(sessionId, NOW);
        verify(credentials, never()).revokeAllOfParticipant(any(), any());

        ParticipantTokenAuthenticator authenticator = new ParticipantTokenAuthenticator(auth);
        ParticipantPrincipal principal = new ParticipantPrincipal(UUID.randomUUID(), sessionId);
        when(auth.authenticate("token")).thenReturn(Optional.of(principal));
        when(auth.authenticate("other")).thenReturn(Optional.empty());

        assertThat(authenticator.role()).isEqualTo(Role.PARTICIPANT);
        assertThat(authenticator.cookieName()).isEqualTo("nr_player");
        assertThat(authenticator.authenticate("token")).containsSame(principal);
        assertThat(authenticator.authenticate("other")).isEmpty();
    }
}
