package ua.nure.neurorobot.realtime.service;

import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import ua.nure.neurorobot.events.api.ParticipantConnectionChanged;

/**
 * Publishes {@link ParticipantConnectionChanged} in a transaction of its own, so listeners that run inside the
 * transaction and listeners that run after commit both fire. Failures are logged and swallowed: presence never breaks a socket.
 */
@Component
public class PresencePublisher {

    private static final Logger LOG = LoggerFactory.getLogger(PresencePublisher.class);

    private final ApplicationEventPublisher events;
    private final TransactionTemplate transaction;
    private final Clock clock;

    /**
     * @param events             application event bus
     * @param transactionManager used to open the new transaction
     * @param clock              time source
     */
    public PresencePublisher(ApplicationEventPublisher events, PlatformTransactionManager transactionManager, Clock clock) {
        this.events = events;
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
    }

    /**
     * Publishes one presence change.
     *
     * @param sessionId     session of the participant
     * @param participantId the participant
     * @param connected     true when the first socket opened, false when the last one closed
     */
    public void changed(UUID sessionId, UUID participantId, boolean connected) {
        try {
            ParticipantConnectionChanged event =
                    new ParticipantConnectionChanged(sessionId, participantId, connected, clock.instant());
            transaction.executeWithoutResult(status -> events.publishEvent(event));
        } catch (RuntimeException e) {
            LOG.warn("Presence change of session {} was not published: {}", sessionId, e.getClass().getSimpleName());
        }
    }
}
