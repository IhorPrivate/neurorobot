package ua.nure.neurorobot.auth.service;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** SPI implemented by {@code sessions}: what {@code auth} and {@code realtime} must know about sessions. */
public interface SessionAccessResolver {

    /** Session whose stored screen token hash equals the argument and that is not purged; empty otherwise. */
    Optional<UUID> sessionIdForScreenToken(String tokenHash);

    /** True when the session exists and belongs to the admin. */
    boolean isAdminOfSession(UUID adminId, UUID sessionId);

    /** When cookies of a session stop working ({@code game_sessions.expires_at}). */
    Optional<Instant> sessionExpiresAt(UUID sessionId);
}
