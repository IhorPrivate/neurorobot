package ua.nure.neurorobot.auth.service;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import ua.nure.neurorobot.events.api.SessionCancelled;

/** Revokes every participant credential of a session once its cancellation has committed. */
@Component
public class ParticipantCredentialRevoker {

    private final ParticipantAuthService participants;

    /**
     * @param participants participant credential service
     */
    public ParticipantCredentialRevoker(ParticipantAuthService participants) {
        this.participants = participants;
    }

    /**
     * Revokes the credentials of the cancelled session in a new transaction.
     *
     * @param event the committed cancellation
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onSessionCancelled(SessionCancelled event) {
        participants.revokeSession(event.sessionId());
    }
}
