package ua.nure.neurorobot.sessions.service;

import java.util.Optional;
import java.util.UUID;
import ua.nure.neurorobot.sessions.dto.SessionSnapshot;

/** Read access to sessions for other modules. */
public interface SessionQuery {

    /** @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND */
    SessionSnapshot snapshot(UUID sessionId);

    /** Session with this join code, whatever its status. */
    Optional<SessionSnapshot> findByCode(String code);

    /** Current state without a lock. */
    SessionState state(UUID sessionId);

    /** Current state under a shared row lock (SELECT ... FOR SHARE); first step of every player command. */
    SessionState lockForPlayerCommand(UUID sessionId);

    /** Time facts for {@link SessionClock}. */
    SessionTiming timing(UUID sessionId);

    /** World and seed of the session. */
    SessionWorld world(UUID sessionId);

    /** @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND or FORBIDDEN */
    void requireOwnedBy(UUID adminId, UUID sessionId);

    /** {@code <public base URL>/player/join?code=<code>} */
    String joinUrl(String code);
}
