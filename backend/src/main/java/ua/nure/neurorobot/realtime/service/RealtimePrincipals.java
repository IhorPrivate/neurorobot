package ua.nure.neurorobot.realtime.service;

import java.security.Principal;
import java.util.Optional;
import org.springframework.security.core.Authentication;
import ua.nure.neurorobot.auth.service.NrPrincipal;

/**
 * Unwraps the user of a socket into the application principal without depending on {@code auth.config}.
 */
public final class RealtimePrincipals {

    private RealtimePrincipals() {
    }

    /**
     * The application principal behind a socket user.
     *
     * @param user the {@code Principal} of a STOMP message or WebSocket session, may be null
     * @return the {@link NrPrincipal}: the user itself, or the principal of an {@link Authentication}; empty otherwise
     */
    public static Optional<NrPrincipal> of(Principal user) {
        if (user instanceof NrPrincipal principal) {
            return Optional.of(principal);
        }
        if (user instanceof Authentication authentication && authentication.getPrincipal() instanceof NrPrincipal principal) {
            return Optional.of(principal);
        }
        return Optional.empty();
    }
}
