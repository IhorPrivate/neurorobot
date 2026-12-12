package ua.nure.neurorobot.participants.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import ua.nure.neurorobot.events.api.ParticipantConnectionChanged;
import ua.nure.neurorobot.infra.config.NeurorobotProperties;
import ua.nure.neurorobot.participants.model.Participant;
import ua.nure.neurorobot.participants.repository.ParticipantRepository;
import ua.nure.neurorobot.participants.service.ParticipantStatusPublisher.StatusChange;

/**
 * Stores the socket presence of a participant with a targeted update (never touching READY, PLAYING or WAITING and never
 * the state version). A disconnect publishes nothing: the presence timeout is the grace period.
 */
@Component
public class PresenceListener {

    private static final Logger LOG = LoggerFactory.getLogger(PresenceListener.class);

    private final ParticipantRepository participants;
    private final ParticipantStatusPublisher statusPublisher;
    private final Clock clock;
    private final Duration presenceTimeout;

    PresenceListener(ParticipantRepository participants, ParticipantStatusPublisher statusPublisher, Clock clock,
                     NeurorobotProperties properties) {
        this.participants = participants;
        this.statusPublisher = statusPublisher;
        this.clock = clock;
        this.presenceTimeout = properties.limits().presenceTimeout();
    }

    /**
     * The first socket opened or the last one closed (published by {@code realtime} in a transaction of its own).
     *
     * @param event the presence change
     */
    @EventListener
    @Transactional
    public void onConnectionChanged(ParticipantConnectionChanged event) {
        Optional<Participant> found = participants.findById(event.participantId());
        if (found.isEmpty()) {
            return;
        }
        Instant now = clock.instant();
        boolean wasOnline = ParticipantMapper.online(found.get(), now, presenceTimeout);
        participants.updateConnection(event.participantId(), event.connected(), now);
        if (event.connected() && !wasOnline) {
            try {
                statusPublisher.publishPresence(event.participantId(), StatusChange.ONLINE, true, now);
            } catch (RuntimeException e) {
                LOG.warn("Presence status of session {} was not published: {}", event.sessionId(), e.getClass().getSimpleName());
            }
        }
    }
}
