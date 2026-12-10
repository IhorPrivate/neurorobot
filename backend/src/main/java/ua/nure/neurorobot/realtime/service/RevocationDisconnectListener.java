package ua.nure.neurorobot.realtime.service;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import ua.nure.neurorobot.auth.service.AdminSessionsRevoked;
import ua.nure.neurorobot.events.api.ParticipantRecovered;

/**
 * Closes the sockets of a principal whose token was revoked, after the revoking transaction committed.
 */
@Component
public class RevocationDisconnectListener {

    private final SocketSessionRegistry sockets;

    /**
     * @param sockets open sockets
     */
    public RevocationDisconnectListener(SocketSessionRegistry sockets) {
        this.sockets = sockets;
    }

    /**
     * A participant recovered on another device: the old token is gone.
     *
     * @param event the recovery
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onParticipantRecovered(ParticipantRecovered event) {
        sockets.closeAll(event.participantId().toString());
    }

    /**
     * Every token of an admin was revoked.
     *
     * @param event the revocation
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onAdminSessionsRevoked(AdminSessionsRevoked event) {
        sockets.closeAll(event.adminId().toString());
    }
}
