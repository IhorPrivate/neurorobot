package ua.nure.neurorobot.participants.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import ua.nure.neurorobot.infra.config.NeurorobotProperties;
import ua.nure.neurorobot.participants.model.Participant;
import ua.nure.neurorobot.participants.repository.ParticipantRepository;
import ua.nure.neurorobot.participants.service.ParticipantStatusPublisher.StatusChange;

/**
 * Publishes OFFLINE for participants whose presence timeout passed since the previous run, and clears every
 * {@code connected} flag at start-up (sockets do not survive a restart).
 */
@Component
public class PresenceSweeper {

    private static final Logger LOG = LoggerFactory.getLogger(PresenceSweeper.class);

    private final ParticipantRepository participants;
    private final ParticipantStatusPublisher statusPublisher;
    private final Clock clock;
    private final Duration presenceTimeout;
    private Instant previousCutoff;

    PresenceSweeper(ParticipantRepository participants, ParticipantStatusPublisher statusPublisher, Clock clock,
                    NeurorobotProperties properties) {
        this.participants = participants;
        this.statusPublisher = statusPublisher;
        this.clock = clock;
        this.presenceTimeout = properties.limits().presenceTimeout();
        this.previousCutoff = clock.instant().minus(presenceTimeout);
    }

    /** Looks for participants that crossed the presence timeout since the previous run and publishes OFFLINE for them. */
    @Scheduled(fixedDelay = 15_000L)
    @Transactional
    public synchronized void sweep() {
        Instant cutoff = clock.instant().minus(presenceTimeout);
        try {
            for (Participant participant : participants.findPresenceTimedOut(previousCutoff, cutoff)) {
                statusPublisher.publish(participant.getId(), StatusChange.OFFLINE);
            }
            previousCutoff = cutoff;
        } catch (RuntimeException e) {
            LOG.warn("Presence sweep failed: {}", e.getClass().getSimpleName());
        }
    }

    /** Clears every {@code connected} flag once the application is up. */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public synchronized void resetConnections() {
        participants.clearConnections();
        previousCutoff = clock.instant().minus(presenceTimeout);
    }
}
