package ua.nure.neurorobot.auth.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.auth.dto.ScreenAccessRequest;
import ua.nure.neurorobot.auth.dto.ScreenAccessResponse;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;

/** Exchanges the screen token of a session for the {@code nr_screen} cookie. */
@Service
public class DefaultScreenAccessService implements ScreenAccessService {

    private static final String DETAIL = "The screen token is not valid for this session.";

    private final SessionAccessResolver sessions;
    private final TokenService tokens;
    private final Clock clock;

    /**
     * @param sessions session lookup by token hash
     * @param tokens   token hashing and cookie header
     * @param clock    application clock
     */
    public DefaultScreenAccessService(SessionAccessResolver sessions, TokenService tokens, Clock clock) {
        this.sessions = sessions;
        this.tokens = tokens;
        this.clock = clock;
    }

    /**
     * {@inheritDoc}
     *
     * <p>Every failure (unknown token, other session, expired session) answers {@code SCREEN_TOKEN_INVALID}
     * with the same detail, so a caller learns nothing about which part was wrong.
     */
    @Override
    public ScreenAccessResult openScreenAccess(UUID sessionId, ScreenAccessRequest request) {
        String token = request == null ? null : request.token();
        if (token == null || token.isBlank()) {
            throw invalid();
        }
        Optional<UUID> found = sessions.sessionIdForScreenToken(tokens.hash(token));
        if (found.isEmpty() || !found.get().equals(sessionId)) {
            throw invalid();
        }
        Instant expiresAt = sessions.sessionExpiresAt(sessionId).orElseThrow(DefaultScreenAccessService::invalid);
        if (!clock.instant().isBefore(expiresAt)) {
            throw invalid();
        }
        return new ScreenAccessResult(new ScreenAccessResponse(sessionId, expiresAt),
                tokens.cookieHeader(Role.SCREEN, token, expiresAt));
    }

    private static ApiException invalid() {
        return new ApiException(ProblemCode.SCREEN_TOKEN_INVALID, DETAIL);
    }
}
