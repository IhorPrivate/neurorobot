package ua.nure.neurorobot.auth.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import ua.nure.neurorobot.auth.model.ParticipantCredential;

/**
 * Database access to {@link ParticipantCredential} (table {@code participant_credentials}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/07-participants}.
 */
public interface ParticipantCredentialRepository extends JpaRepository<ParticipantCredential, UUID> {
}
