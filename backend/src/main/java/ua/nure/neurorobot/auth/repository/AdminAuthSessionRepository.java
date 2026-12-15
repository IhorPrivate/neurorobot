package ua.nure.neurorobot.auth.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ua.nure.neurorobot.auth.model.AdminAuthSession;

/**
 * Database access to {@link AdminAuthSession} (table {@code admin_auth_sessions}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/01-admin-auth}.
 */
public interface AdminAuthSessionRepository extends JpaRepository<AdminAuthSession, UUID> {

    /** Token row by the SHA-256 hash of the raw token. */
    Optional<AdminAuthSession> findByTokenHash(String tokenHash);

    /** The unrevoked token of the admin that expires last and is still valid at {@code now}. */
    Optional<AdminAuthSession> findFirstByAdminIdAndRevokedAtIsNullAndExpiresAtAfterOrderByExpiresAtDesc(UUID adminId, Instant now);

    /** Revokes every unrevoked token of the admin; returns the number changed. */
    @Modifying(clearAutomatically = true)
    @Query("update AdminAuthSession s set s.revokedAt = :now where s.adminId = :adminId and s.revokedAt is null")
    int revokeAllOfAdmin(@Param("adminId") UUID adminId, @Param("now") Instant now);
}
