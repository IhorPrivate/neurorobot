package ua.nure.neurorobot.realtime.service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import ua.nure.neurorobot.auth.service.NrPrincipal;
import ua.nure.neurorobot.auth.service.ParticipantPrincipal;

/**
 * Open sockets by principal name: closes them on token loss, closes sockets marked after a refused frame and
 * signals presence of participants (first socket opened, last socket closed).
 */
@Component
public class SocketSessionRegistry {

    private static final Logger LOG = LoggerFactory.getLogger(SocketSessionRegistry.class);

    private final PresencePublisher presence;
    private final ConcurrentHashMap<String, Entry> byName = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, NrPrincipal> ownerBySessionId = new ConcurrentHashMap<>();
    private final Set<String> marked = ConcurrentHashMap.newKeySet();

    /**
     * @param presence publisher of presence changes
     */
    public SocketSessionRegistry(PresencePublisher presence) {
        this.presence = presence;
    }

    /**
     * Records an open socket. Sockets without an application principal are not tracked.
     *
     * @param session the established WebSocket session
     */
    public void register(WebSocketSession session) {
        Optional<NrPrincipal> principal = RealtimePrincipals.of(session.getPrincipal());
        if (principal.isEmpty()) {
            return;
        }
        NrPrincipal owner = principal.get();
        ownerBySessionId.put(session.getId(), owner);
        while (true) {
            Entry entry = byName.computeIfAbsent(owner.getName(), name -> new Entry());
            synchronized (entry) {
                if (entry.dead) {
                    continue;
                }
                boolean first = entry.sessions.isEmpty();
                entry.sessions.add(session);
                if (first && owner instanceof ParticipantPrincipal participant) {
                    presence.changed(participant.sessionId(), participant.participantId(), true);
                }
                return;
            }
        }
    }

    /**
     * Forgets a closed socket.
     *
     * @param session the closed WebSocket session
     */
    public void unregister(WebSocketSession session) {
        marked.remove(session.getId());
        NrPrincipal owner = ownerBySessionId.remove(session.getId());
        if (owner == null) {
            return;
        }
        Entry entry = byName.get(owner.getName());
        if (entry == null) {
            return;
        }
        synchronized (entry) {
            if (!entry.sessions.remove(session) || !entry.sessions.isEmpty()) {
                return;
            }
            entry.dead = true;
            byName.remove(owner.getName(), entry);
            if (owner instanceof ParticipantPrincipal participant) {
                presence.changed(participant.sessionId(), participant.participantId(), false);
            }
        }
    }

    /**
     * Marks a socket to be closed once the frame being handled has been answered.
     *
     * @param sessionId the WebSocket session id (the STOMP {@code simpSessionId})
     */
    public void markForClose(String sessionId) {
        if (sessionId != null) {
            marked.add(sessionId);
        }
    }

    /**
     * Closes the socket when it was marked, with {@link CloseStatus#POLICY_VIOLATION}.
     *
     * @param session the WebSocket session whose frame was just handled
     */
    public void closeMarked(WebSocketSession session) {
        if (marked.remove(session.getId())) {
            close(session);
        }
    }

    /**
     * Closes every socket of a principal name; an unknown name is a no-op.
     *
     * @param principalName {@code Principal.getName()} of the principal whose token was revoked
     */
    public void closeAll(String principalName) {
        Entry entry = byName.get(principalName);
        if (entry == null) {
            return;
        }
        List<WebSocketSession> snapshot;
        synchronized (entry) {
            snapshot = new ArrayList<>(entry.sessions);
        }
        snapshot.forEach(this::close);
    }

    private void close(WebSocketSession session) {
        try {
            session.close(CloseStatus.POLICY_VIOLATION);
        } catch (IOException | RuntimeException e) {
            LOG.debug("Socket {} could not be closed: {}", session.getId(), e.getClass().getSimpleName());
        }
    }

    private static final class Entry {
        private final Set<WebSocketSession> sessions = ConcurrentHashMap.newKeySet();
        private boolean dead;
    }
}
