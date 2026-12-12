package ua.nure.neurorobot.auth.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.nure.neurorobot.auth.model.ParticipantCredential;
import ua.nure.neurorobot.auth.repository.ParticipantCredentialRepository;

/** Real {@link ParticipantAuthService}: hashed player tokens and recovery codes in {@code participant_credentials}. */
@Service
public class DefaultParticipantAuthService implements ParticipantAuthService {

    private static final Duration LAST_USED_GRANULARITY = Duration.ofSeconds(60);

    private final ParticipantCredentialRepository credentials;
    private final TokenService tokens;
    private final Clock clock;

    /**
     * @param credentials credential rows
     * @param tokens      token service (random values and hashes)
     * @param clock       application clock
     */
    public DefaultParticipantAuthService(ParticipantCredentialRepository credentials, TokenService tokens, Clock clock) {
        this.credentials = credentials;
        this.tokens = tokens;
        this.clock = clock;
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public IssuedParticipantCredential issueParticipantToken(UUID participantId, UUID sessionId, Instant expiresAt) {
        Instant now = clock.instant();
        credentials.revokeAllOfParticipant(participantId, now);
        String rawToken = tokens.newToken();
        String code = tokens.newRecoveryCode();
        credentials.save(newRow(participantId, sessionId, tokens.hash(rawToken), tokens.recoveryHash(sessionId, code), expiresAt, now));
        return new IssuedParticipantCredential(participantId, sessionId, rawToken, code, expiresAt);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public Optional<ParticipantPrincipal> authenticate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        Optional<ParticipantCredential> row = credentials.findByTokenHash(tokens.hash(rawToken))
                .filter(c -> c.getRevokedAt() == null && now.isBefore(c.getExpiresAt()));
        row.ifPresent(c -> {
            Instant last = c.getLastUsedAt();
            if (last == null || Duration.between(last, now).compareTo(LAST_USED_GRANULARITY) > 0) {
                c.setLastUsedAt(now);
            }
        });
        return row.map(c -> new ParticipantPrincipal(c.getParticipantId(), c.getSessionId()));
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public Optional<IssuedParticipantCredential> recoverWithCode(UUID sessionId, String recoveryCode, Instant expiresAt) {
        if (recoveryCode == null || recoveryCode.isBlank()) {
            return Optional.empty();
        }
        String recoveryHash = tokens.recoveryHash(sessionId, recoveryCode);
        Optional<ParticipantCredential> active = credentials.findBySessionIdAndRecoveryHashAndRevokedAtIsNull(sessionId, recoveryHash);
        if (active.isEmpty()) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        UUID participantId = active.get().getParticipantId();
        active.get().setRevokedAt(now);
        credentials.saveAndFlush(active.get());
        String rawToken = tokens.newToken();
        credentials.save(newRow(participantId, sessionId, tokens.hash(rawToken), recoveryHash, expiresAt, now));
        return Optional.of(new IssuedParticipantCredential(participantId, sessionId, rawToken, null, expiresAt));
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public void revokeSession(UUID sessionId) {
        credentials.revokeAllOfSession(sessionId, clock.instant());
    }

    private static ParticipantCredential newRow(UUID participantId, UUID sessionId, String tokenHash, String recoveryHash,
            Instant expiresAt, Instant now) {
        ParticipantCredential row = new ParticipantCredential();
        row.setParticipantId(participantId);
        row.setSessionId(sessionId);
        row.setTokenHash(tokenHash);
        row.setRecoveryHash(recoveryHash);
        row.setExpiresAt(expiresAt);
        row.setCreatedAt(now);
        return row;
    }
}
