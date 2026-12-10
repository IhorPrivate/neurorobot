package ua.nure.neurorobot.wallet.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import ua.nure.neurorobot.wallet.model.Purchase;

/**
 * Database access to {@link Purchase} (table {@code purchases}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/09-wallet-upgrades}.
 */
public interface PurchaseRepository extends JpaRepository<Purchase, UUID> {
}
