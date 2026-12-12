package ua.nure.neurorobot.realtime.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.stereotype.Component;
import ua.nure.neurorobot.auth.service.NrPrincipal;
import ua.nure.neurorobot.realtime.service.RealtimePrincipals;
import ua.nure.neurorobot.realtime.service.SocketSessionRegistry;
import ua.nure.neurorobot.realtime.service.SubscriptionAuthorizer;

/**
 * Inbound frame policy of events.md sections 1 and 2: CONNECT needs an authenticated principal, SUBSCRIBE must pass
 * {@link SubscriptionAuthorizer}, SEND and every other client command is refused. A refusal answers with an
 * {@code ERROR} frame and marks the socket, which {@link TrackingHandlerDecoratorFactory} then closes.
 */
@Component
public class InboundAccessInterceptor implements ChannelInterceptor {

    private static final Logger LOG = LoggerFactory.getLogger(InboundAccessInterceptor.class);
    private static final String DENIED = "Access denied";

    private final SubscriptionAuthorizer authorizer;
    private final SocketSessionRegistry sockets;

    /**
     * @param authorizer decides subscriptions
     * @param sockets    marks the sockets to close
     */
    public InboundAccessInterceptor(SubscriptionAuthorizer authorizer, SocketSessionRegistry sockets) {
        this.authorizer = authorizer;
        this.sockets = sockets;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(message);
        StompCommand command = accessor.getCommand();
        if (command == null) {
            return message;
        }
        boolean allowed = switch (command) {
            case CONNECT, STOMP -> RealtimePrincipals.of(accessor.getUser()).isPresent();
            case SUBSCRIBE -> RealtimePrincipals.of(accessor.getUser())
                    .map(principal -> mayAccess(principal, accessor.getDestination()))
                    .orElse(false);
            case DISCONNECT, UNSUBSCRIBE -> true;
            default -> false;
        };
        if (!allowed) {
            LOG.debug("Frame {} of socket {} refused", command, accessor.getSessionId());
            sockets.markForClose(accessor.getSessionId());
            throw new MessageDeliveryException(message, DENIED);
        }
        return message;
    }

    private boolean mayAccess(NrPrincipal principal, String destination) {
        return authorizer.mayAccess(principal, destination);
    }
}
