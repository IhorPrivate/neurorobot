package ua.nure.neurorobot.realtime.service;

import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import ua.nure.neurorobot.auth.service.AdminPrincipal;
import ua.nure.neurorobot.auth.service.NrPrincipal;
import ua.nure.neurorobot.auth.service.ParticipantPrincipal;
import ua.nure.neurorobot.auth.service.ScreenPrincipal;
import ua.nure.neurorobot.auth.service.SessionAccessResolver;

/**
 * Decides which destinations a principal may subscribe to (events.md section 2). Everything not listed is refused;
 * a failing {@link SessionAccessResolver} means refused.
 */
@Component
public class SubscriptionAuthorizer {

    private static final Logger LOG = LoggerFactory.getLogger(SubscriptionAuthorizer.class);

    private static final String SESSION_PREFIX = RealtimeDestinations.TOPIC_PREFIX + "/session.";
    private static final String ADMIN_PREFIX = RealtimeDestinations.TOPIC_PREFIX + "/admin.";
    private static final String SCREEN_PREFIX = RealtimeDestinations.TOPIC_PREFIX + "/screen.";

    private final SessionAccessResolver accessResolver;

    /**
     * @param accessResolver answers whether an admin owns a session
     */
    public SubscriptionAuthorizer(SessionAccessResolver accessResolver) {
        this.accessResolver = accessResolver;
    }

    /**
     * Whether the principal may subscribe to the destination.
     *
     * @param principal   the caller
     * @param destination the destination of the SUBSCRIBE frame, may be null
     * @return true only for the destinations events.md section 2 allows to this principal
     */
    public boolean mayAccess(NrPrincipal principal, String destination) {
        if (principal == null || destination == null) {
            return false;
        }
        return switch (principal) {
            case ParticipantPrincipal participant -> mayParticipant(participant, destination);
            case AdminPrincipal admin -> mayAdmin(admin, destination);
            case ScreenPrincipal screen -> mayScreen(screen, destination);
        };
    }

    private boolean mayParticipant(ParticipantPrincipal participant, String destination) {
        if (RealtimeDestinations.PLAYER_SUBSCRIPTION.equals(destination)) {
            return true;
        }
        return parseId(destination, SESSION_PREFIX).filter(participant.sessionId()::equals).isPresent();
    }

    private boolean mayAdmin(AdminPrincipal admin, String destination) {
        Optional<UUID> sessionId = parseId(destination, SESSION_PREFIX);
        if (sessionId.isEmpty()) {
            sessionId = parseId(destination, ADMIN_PREFIX);
        }
        if (sessionId.isEmpty()) {
            return false;
        }
        try {
            return accessResolver.isAdminOfSession(admin.adminId(), sessionId.get());
        } catch (RuntimeException e) {
            LOG.warn("Session ownership check failed, subscription refused: {}", e.getClass().getSimpleName());
            return false;
        }
    }

    private boolean mayScreen(ScreenPrincipal screen, String destination) {
        return parseId(destination, SESSION_PREFIX).filter(screen.sessionId()::equals).isPresent()
                || parseId(destination, SCREEN_PREFIX).filter(screen.sessionId()::equals).isPresent();
    }

    /** The UUID after the prefix, only when it is in canonical lower-case form and nothing follows it. */
    private static Optional<UUID> parseId(String destination, String prefix) {
        if (!destination.startsWith(prefix)) {
            return Optional.empty();
        }
        String suffix = destination.substring(prefix.length());
        try {
            UUID id = UUID.fromString(suffix);
            return id.toString().equals(suffix) ? Optional.of(id) : Optional.empty();
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
