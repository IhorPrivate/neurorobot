package ua.nure.neurorobot.auth.service;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Skeleton stand-in for {@link ParticipantAuthService} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/07-participants} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubParticipantAuthService implements ParticipantAuthService {

    @Override
    public IssuedParticipantCredential issueParticipantToken(UUID participantId, UUID sessionId, Instant expiresAt) {
        throw new UnsupportedOperationException("ParticipantAuthService.issueParticipantToken is not implemented yet (feature/07-participants)");
    }

    @Override
    public Optional<ParticipantPrincipal> authenticate(String rawToken) {
        return Optional.empty();
    }

    @Override
    public Optional<IssuedParticipantCredential> recoverWithCode(UUID sessionId, String recoveryCode, Instant expiresAt) {
        return Optional.empty();
    }

    @Override
    public void revokeSession(UUID sessionId) {
        throw new UnsupportedOperationException("ParticipantAuthService.revokeSession is not implemented yet (feature/07-participants)");
    }
}
