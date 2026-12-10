package ua.nure.neurorobot.auth.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ua.nure.neurorobot.auth.model.AdminAccount;

/**
 * Database access to {@link AdminAccount} (table {@code admin_accounts}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/01-admin-auth}.
 */
public interface AdminAccountRepository extends JpaRepository<AdminAccount, UUID> {

    /** Account by its unique user name. */
    Optional<AdminAccount> findByUsername(String username);

    /** Deactivates every active account whose user name differs; returns the number changed. */
    @Modifying(clearAutomatically = true)
    @Query("update AdminAccount a set a.active = false where a.username <> :username and a.active = true")
    int deactivateAllExcept(@Param("username") String username);
}
