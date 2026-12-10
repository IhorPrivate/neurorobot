package ua.nure.neurorobot.realtime.config;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;
import org.springframework.web.socket.handler.WebSocketHandlerDecoratorFactory;
import ua.nure.neurorobot.realtime.service.SocketSessionRegistry;

/**
 * Wraps the STOMP WebSocket handler: registers every socket, closes a socket marked after a refused frame once the
 * frame was answered, and forgets closed sockets. Added in {@link StompConfig}.
 */
@Component
public class TrackingHandlerDecoratorFactory implements WebSocketHandlerDecoratorFactory {

    private final SocketSessionRegistry sockets;

    /**
     * @param sockets registry of open sockets
     */
    public TrackingHandlerDecoratorFactory(SocketSessionRegistry sockets) {
        this.sockets = sockets;
    }

    @Override
    public WebSocketHandler decorate(WebSocketHandler handler) {
        return new WebSocketHandlerDecorator(handler) {
            @Override
            public void afterConnectionEstablished(WebSocketSession session) throws Exception {
                super.afterConnectionEstablished(session);
                sockets.register(session);
            }

            @Override
            public void handleMessage(WebSocketSession session, WebSocketMessage<?> message) throws Exception {
                try {
                    super.handleMessage(session, message);
                } finally {
                    sockets.closeMarked(session);
                }
            }

            @Override
            public void afterConnectionClosed(WebSocketSession session, CloseStatus closeStatus) throws Exception {
                try {
                    super.afterConnectionClosed(session, closeStatus);
                } finally {
                    sockets.unregister(session);
                }
            }
        };
    }
}
