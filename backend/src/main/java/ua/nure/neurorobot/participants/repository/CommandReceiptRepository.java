package ua.nure.neurorobot.participants.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ua.nure.neurorobot.participants.model.CommandReceipt;
import ua.nure.neurorobot.participants.model.CommandReceiptId;

/**
 * Database access to {@link CommandReceipt} (table {@code command_receipts}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/07-participants}.
 */
public interface CommandReceiptRepository extends JpaRepository<CommandReceipt, CommandReceiptId> {
}
