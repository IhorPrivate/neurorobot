package ua.nure.neurorobot.realtime.config;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;
import ua.nure.neurorobot.realtime.service.SocketSessionRegistry;

/** Row U33 (decorator half). */
class TrackingHandlerDecoratorFactoryTest {

    private final SocketSessionRegistry sockets = mock(SocketSessionRegistry.class);
    private final WebSocketHandler handler = mock(WebSocketHandler.class);
    private final WebSocketSession session = mock(WebSocketSession.class);
    private final WebSocketHandler decorated = new TrackingHandlerDecoratorFactory(sockets).decorate(handler);

    // U33: goes red when register, closeMarked or unregister is missing, or closeMarked runs before the handler.
    @Test
    void U33_decorator_registersClosesMarkedAfterTheMessageAndUnregisters() throws Exception {
        TextMessage message = new TextMessage("frame");

        decorated.afterConnectionEstablished(session);
        decorated.handleMessage(session, message);
        decorated.afterConnectionClosed(session, CloseStatus.NORMAL);

        InOrder order = inOrder(handler, sockets);
        order.verify(handler).afterConnectionEstablished(session);
        order.verify(sockets).register(session);
        order.verify(handler).handleMessage(session, message);
        order.verify(sockets).closeMarked(session);
        order.verify(handler).afterConnectionClosed(session, CloseStatus.NORMAL);
        order.verify(sockets).unregister(session);

        // when the handler throws, the socket is still closed if marked and still forgotten
        SocketSessionRegistry failingSockets = mock(SocketSessionRegistry.class);
        WebSocketHandler failingHandler = mock(WebSocketHandler.class);
        WebSocketHandler failing = new TrackingHandlerDecoratorFactory(failingSockets).decorate(failingHandler);
        doThrow(new IllegalStateException("refused")).when(failingHandler).handleMessage(session, message);
        doThrow(new IllegalStateException("close failed")).when(failingHandler).afterConnectionClosed(session, CloseStatus.NORMAL);

        assertThatThrownBy(() -> failing.handleMessage(session, message)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> failing.afterConnectionClosed(session, CloseStatus.NORMAL)).isInstanceOf(IllegalStateException.class);

        verify(failingSockets).closeMarked(session);
        verify(failingSockets).unregister(session);
    }
}
