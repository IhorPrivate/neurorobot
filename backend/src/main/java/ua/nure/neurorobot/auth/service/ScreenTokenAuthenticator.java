package ua.nure.neurorobot.auth.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Turns the {@code nr_screen} cookie value (the screen token itself) into a {@link ScreenPrincipal}. */
@Component
public class ScreenTokenAuthenticator implements RoleTokenAuthenticator {

    private final SessionAccessResolver sessions;
    private final TokenService tokens;
    private final Clock clock;

    /**
     * @param sessions session lookup by token hash
     * @param tokens   token hashing
     * @param clock    application clock
     */
    public ScreenTokenAuthenticator(SessionAccessResolver sessions, TokenService tokens, Clock clock) {
        this.sessions = sessions;
        this.tokens = tokens;
        this.clock = clock;
    }

    /** {@inheritDoc} */
    @Override
    public Role role() {
        return Role.SCREEN;
    }

    /** {@inheritDoc} */
    @Override
    public String cookieName() {
        return "nr_screen";
    }

    /** {@inheritDoc} */
    @Override
    public Optional<NrPrincipal> authenticate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return Optional.empty();
        }
        Optional<UUID> sessionId = sessions.sessionIdForScreenToken(tokens.hash(rawToken));
        if (sessionId.isEmpty()) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        return sessions.sessionExpiresAt(sessionId.get())
                .filter(now::isBefore)
                .map(e -> (NrPrincipal) new ScreenPrincipal(sessionId.get()));
    }
}
