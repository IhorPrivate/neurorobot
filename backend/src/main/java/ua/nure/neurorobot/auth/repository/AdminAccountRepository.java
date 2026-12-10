package ua.nure.neurorobot.auth.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import ua.nure.neurorobot.auth.model.AdminAccount;

/**
 * Database access to {@link AdminAccount} (table {@code admin_accounts}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/01-admin-auth}.
 */
public interface AdminAccountRepository extends JpaRepository<AdminAccount, UUID> {
}
