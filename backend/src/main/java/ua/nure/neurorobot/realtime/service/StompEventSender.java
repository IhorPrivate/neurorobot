package ua.nure.neurorobot.realtime.service;

import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.MediaType;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import ua.nure.neurorobot.realtime.dto.EventEnvelope;

/**
 * Puts one {@link RealtimeMessage} into its envelope and sends it to every audience over the STOMP broker.
 * A failed send is logged (type and session id only) and dropped.
 */
@Component
public class StompEventSender {

    private static final Logger LOG = LoggerFactory.getLogger(StompEventSender.class);
    private static final String EVENT_TYPE_HEADER = "event-type";

    private final ObjectProvider<SimpMessagingTemplate> template;
    private final Clock clock;

    /**
     * @param template the broker template, resolved lazily to avoid a cycle with the broker configuration
     * @param clock    time source of {@code at}
     */
    public StompEventSender(ObjectProvider<SimpMessagingTemplate> template, Clock clock) {
        this.template = template;
        this.clock = clock;
    }

    /**
     * Sends the message to each of its audiences.
     *
     * @param message        what to send
     * @param sessionVersion the version stamped on the envelope
     */
    public void send(RealtimeMessage message, long sessionVersion) {
        EventEnvelope<Object> envelope =
                new EventEnvelope<>(UUID.randomUUID(), message.type(), clock.instant(), sessionVersion, message.data());
        for (Audience audience : message.audiences()) {
            try {
                sendTo(audience, message, envelope);
            } catch (RuntimeException e) {
                LOG.warn("Event {} of session {} to {} was dropped: {}", message.type(), message.sessionId(), audience,
                        e.getClass().getSimpleName());
            }
        }
    }

    private void sendTo(Audience audience, RealtimeMessage message, EventEnvelope<Object> envelope) {
        SimpMessagingTemplate messaging = template.getObject();
        switch (audience) {
            case SESSION -> messaging.convertAndSend(RealtimeDestinations.session(message.sessionId()), envelope, headers(message));
            case ADMIN -> messaging.convertAndSend(RealtimeDestinations.admin(message.sessionId()), envelope, headers(message));
            case SCREEN -> messaging.convertAndSend(RealtimeDestinations.screen(message.sessionId()), envelope, headers(message));
            case PLAYER -> messaging.convertAndSendToUser(message.participantId().toString(), RealtimeDestinations.PLAYER_QUEUE,
                    envelope, headers(message));
        }
    }

    private static java.util.Map<String, Object> headers(RealtimeMessage message) {
        SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
        accessor.setContentType(MediaType.APPLICATION_JSON);
        accessor.setNativeHeader(EVENT_TYPE_HEADER, message.type());
        accessor.setLeaveMutable(true);
        return accessor.getMessageHeaders();
    }
}
