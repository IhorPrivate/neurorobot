package ua.nure.neurorobot.auth.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import ua.nure.neurorobot.auth.model.AdminAuthSession;

/**
 * Database access to {@link AdminAuthSession} (table {@code admin_auth_sessions}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/01-admin-auth}.
 */
public interface AdminAuthSessionRepository extends JpaRepository<AdminAuthSession, UUID> {
}
