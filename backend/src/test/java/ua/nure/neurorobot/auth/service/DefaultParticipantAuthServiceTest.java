package ua.nure.neurorobot.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import ua.nure.neurorobot.auth.model.ParticipantCredential;
import ua.nure.neurorobot.auth.repository.ParticipantCredentialRepository;

/** Rows U36 to U38: hashed participant tokens and recovery codes. */
class DefaultParticipantAuthServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    private static final Instant EXPIRES = NOW.plus(Duration.ofHours(4));
    private static final String TOKEN_HASH = "a".repeat(64);
    private static final String RECOVERY_HASH = "b".repeat(64);
    private static final String NEW_TOKEN_HASH = "c".repeat(64);

    private final UUID participantId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final ParticipantCredentialRepository credentials = mock(ParticipantCredentialRepository.class);
    private final TokenService tokens = mock(TokenService.class);
    private final DefaultParticipantAuthService service =
            new DefaultParticipantAuthService(credentials, tokens, Clock.fixed(NOW, ZoneOffset.UTC));

    private ParticipantCredential row(Instant expiresAt, Instant revokedAt, Instant lastUsedAt) {
        ParticipantCredential row = new ParticipantCredential();
        row.setParticipantId(participantId);
        row.setSessionId(sessionId);
        row.setTokenHash(TOKEN_HASH);
        row.setRecoveryHash(RECOVERY_HASH);
        row.setExpiresAt(expiresAt);
        row.setRevokedAt(revokedAt);
        row.setLastUsedAt(lastUsedAt);
        row.setCreatedAt(NOW.minusSeconds(3600));
        return row;
    }

    @Test
    @DisplayName("U36 issueParticipantToken revokes the old credentials before the insert and stores only hashes; raw values live in the result only")
    void u36_issueParticipantToken_storesHashesOnly() {
        // red when the raw token is stored instead of its hash
        when(tokens.newToken()).thenReturn("raw-token");
        when(tokens.newRecoveryCode()).thenReturn("ABCD-EFGH");
        when(tokens.hash("raw-token")).thenReturn(TOKEN_HASH);
        when(tokens.recoveryHash(sessionId, "ABCD-EFGH")).thenReturn(RECOVERY_HASH);

        IssuedParticipantCredential issued = service.issueParticipantToken(participantId, sessionId, EXPIRES);

        InOrder order = inOrder(credentials);
        order.verify(credentials).revokeAllOfParticipant(participantId, NOW);
        ArgumentCaptor<ParticipantCredential> saved = ArgumentCaptor.forClass(ParticipantCredential.class);
        order.verify(credentials).save(saved.capture());
        ParticipantCredential stored = saved.getValue();
        assertThat(stored.getTokenHash()).isEqualTo(TOKEN_HASH).isNotEqualTo("raw-token");
        assertThat(stored.getRecoveryHash()).isEqualTo(RECOVERY_HASH).isNotEqualTo("ABCD-EFGH");
        assertThat(stored.getParticipantId()).isEqualTo(participantId);
        assertThat(stored.getSessionId()).isEqualTo(sessionId);
        assertThat(stored.getExpiresAt()).isEqualTo(EXPIRES);
        assertThat(stored.getCreatedAt()).isEqualTo(NOW);
        assertThat(stored.getRevokedAt()).isNull();
        assertThat(issued.rawToken()).isEqualTo("raw-token");
        assertThat(issued.recoveryCode()).isEqualTo("ABCD-EFGH");
        assertThat(issued.participantId()).isEqualTo(participantId);
        assertThat(issued.sessionId()).isEqualTo(sessionId);
        assertThat(issued.expiresAt()).isEqualTo(EXPIRES);
    }

    @Test
    @DisplayName("U37 authenticate: blank, unknown, revoked and expired tokens are empty; a valid token is the principal; last_used_at only when null or older than 60 s")
    void u37_authenticate() {
        // red when revoked_at is ignored: a revoked token authenticates
        assertThat(service.authenticate(null)).isEmpty();
        assertThat(service.authenticate("  ")).isEmpty();
        verifyNoInteractions(credentials);

        when(tokens.hash("unknown")).thenReturn("1".repeat(64));
        when(credentials.findByTokenHash("1".repeat(64))).thenReturn(Optional.empty());
        assertThat(service.authenticate("unknown")).isEmpty();

        when(tokens.hash("revoked")).thenReturn("2".repeat(64));
        when(credentials.findByTokenHash("2".repeat(64))).thenReturn(Optional.of(row(EXPIRES, NOW.minusSeconds(5), null)));
        assertThat(service.authenticate("revoked")).isEmpty();

        when(tokens.hash("expired")).thenReturn("3".repeat(64));
        when(credentials.findByTokenHash("3".repeat(64))).thenReturn(Optional.of(row(NOW, null, null)));
        assertThat(service.authenticate("expired")).isEmpty();

        ParticipantCredential fresh = row(EXPIRES, null, null);
        when(tokens.hash("fresh")).thenReturn("4".repeat(64));
        when(credentials.findByTokenHash("4".repeat(64))).thenReturn(Optional.of(fresh));
        Optional<ParticipantPrincipal> principal = service.authenticate("fresh");
        assertThat(principal).contains(new ParticipantPrincipal(participantId, sessionId));
        assertThat(fresh.getLastUsedAt()).isEqualTo(NOW);

        ParticipantCredential recent = row(EXPIRES, null, NOW.minusSeconds(60));
        when(tokens.hash("recent")).thenReturn("5".repeat(64));
        when(credentials.findByTokenHash("5".repeat(64))).thenReturn(Optional.of(recent));
        assertThat(service.authenticate("recent")).isPresent();
        assertThat(recent.getLastUsedAt()).isEqualTo(NOW.minusSeconds(60));

        ParticipantCredential old = row(EXPIRES, null, NOW.minusSeconds(61));
        when(tokens.hash("old")).thenReturn("6".repeat(64));
        when(credentials.findByTokenHash("6".repeat(64))).thenReturn(Optional.of(old));
        assertThat(service.authenticate("old")).isPresent();
        assertThat(old.getLastUsedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("U38 recoverWithCode revokes the old credential first, issues a new token with the same recovery hash and no recovery code; no match is empty")
    void u38_recoverWithCode() {
        // red when a new recovery hash is stored: the printed recovery code would stop working
        ParticipantCredential old = row(EXPIRES, null, null);
        when(tokens.recoveryHash(sessionId, "ABCD-EFGH")).thenReturn(RECOVERY_HASH);
        when(credentials.findBySessionIdAndRecoveryHashAndRevokedAtIsNull(sessionId, RECOVERY_HASH)).thenReturn(Optional.of(old));
        when(tokens.newToken()).thenReturn("new-token");
        when(tokens.hash("new-token")).thenReturn(NEW_TOKEN_HASH);

        Optional<IssuedParticipantCredential> result = service.recoverWithCode(sessionId, "ABCD-EFGH", EXPIRES);

        assertThat(result).isPresent();
        assertThat(result.get().rawToken()).isEqualTo("new-token");
        assertThat(result.get().recoveryCode()).isNull();
        assertThat(result.get().participantId()).isEqualTo(participantId);
        assertThat(result.get().sessionId()).isEqualTo(sessionId);
        assertThat(result.get().expiresAt()).isEqualTo(EXPIRES);
        assertThat(old.getRevokedAt()).isEqualTo(NOW);
        InOrder order = inOrder(credentials);
        order.verify(credentials).saveAndFlush(old);
        ArgumentCaptor<ParticipantCredential> saved = ArgumentCaptor.forClass(ParticipantCredential.class);
        order.verify(credentials).save(saved.capture());
        assertThat(saved.getValue().getRecoveryHash()).isEqualTo(RECOVERY_HASH);
        assertThat(saved.getValue().getTokenHash()).isEqualTo(NEW_TOKEN_HASH);
        assertThat(saved.getValue().getParticipantId()).isEqualTo(participantId);
        assertThat(saved.getValue().getRevokedAt()).isNull();

        when(tokens.recoveryHash(sessionId, "WXYZ-2345")).thenReturn("9".repeat(64));
        when(credentials.findBySessionIdAndRecoveryHashAndRevokedAtIsNull(sessionId, "9".repeat(64))).thenReturn(Optional.empty());
        assertThat(service.recoverWithCode(sessionId, "WXYZ-2345", EXPIRES)).isEmpty();
        assertThat(service.recoverWithCode(sessionId, " ", EXPIRES)).isEmpty();
        assertThat(service.recoverWithCode(sessionId, null, EXPIRES)).isEmpty();
        verify(credentials, times(1)).save(any());
    }
}
