package ua.nure.neurorobot.realtime.config;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;

/**
 * Refuses every inbound {@code SEND} frame (events.md section 1): commands go through REST only. The refusal is
 * answered with an {@code ERROR} frame and the connection is closed.
 */
public class RejectSendInterceptor implements ChannelInterceptor {

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(message);
        if (StompCommand.SEND.equals(accessor.getCommand())) {
            throw new MessageDeliveryException(message, "SEND is not accepted; commands go through REST");
        }
        return message;
    }
}
