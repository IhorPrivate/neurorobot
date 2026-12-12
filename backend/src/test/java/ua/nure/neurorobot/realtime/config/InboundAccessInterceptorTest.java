package ua.nure.neurorobot.realtime.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.security.Principal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.authentication.TestingAuthenticationToken;
import ua.nure.neurorobot.auth.service.ParticipantPrincipal;
import ua.nure.neurorobot.realtime.service.SocketSessionRegistry;
import ua.nure.neurorobot.realtime.service.SubscriptionAuthorizer;

/** Rows U09, U10, U11 and U15. */
class InboundAccessInterceptorTest {

    private static final String SOCKET = "ws-1";
    private final SubscriptionAuthorizer authorizer = mock(SubscriptionAuthorizer.class);
    private final SocketSessionRegistry sockets = mock(SocketSessionRegistry.class);
    private final MessageChannel channel = mock(MessageChannel.class);
    private final InboundAccessInterceptor interceptor = new InboundAccessInterceptor(authorizer, sockets);

    private final UUID sessionId = UUID.randomUUID();
    private final ParticipantPrincipal player = new ParticipantPrincipal(UUID.randomUUID(), sessionId);

    private static Message<byte[]> frame(StompCommand command, Principal user, String destination) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
        accessor.setSessionId(SOCKET);
        if (user != null) {
            accessor.setUser(user);
        }
        if (destination != null) {
            accessor.setDestination(destination);
        }
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    // U09: goes red when SEND is returned unchanged, or the destination or the principal name is put in the text.
    @Test
    void U09_send_isRefusedWithAGenericTextAndTheSocketIsMarked() {
        String destination = "/topic/session." + sessionId;
        Message<byte[]> send = frame(StompCommand.SEND, player, destination);

        Throwable thrown = catchThrowable(() -> interceptor.preSend(send, channel));

        assertThat(thrown).isInstanceOf(MessageDeliveryException.class);
        assertThat(thrown.getMessage()).isEqualTo("Access denied");
        assertThat(thrown.getMessage()).doesNotContain(destination).doesNotContain(player.getName());

        verify(sockets).markForClose(SOCKET);
    }

    // U10: goes red when the authorizer answer is ignored.
    @Test
    void U10_subscribe_followsTheAuthorizer() {
        String destination = "/topic/session." + sessionId;
        Message<byte[]> subscribe = frame(StompCommand.SUBSCRIBE, player, destination);

        when(authorizer.mayAccess(player, destination)).thenReturn(false);
        assertThatThrownBy(() -> interceptor.preSend(subscribe, channel)).isInstanceOf(MessageDeliveryException.class);
        verify(sockets).markForClose(SOCKET);

        when(authorizer.mayAccess(player, destination)).thenReturn(true);
        assertThat(interceptor.preSend(subscribe, channel)).isSameAs(subscribe);
        verify(sockets, times(1)).markForClose(SOCKET);
    }

    // U11: goes red when UNSUBSCRIBE is refused, or CONNECT is accepted without a user.
    @Test
    void U11_connectNeedsAPrincipal_otherLifecycleFramesPass() {
        Message<byte[]> connect = frame(StompCommand.CONNECT, player, null);
        Message<byte[]> stomp = frame(StompCommand.STOMP, player, null);
        Message<byte[]> anonymousConnect = frame(StompCommand.CONNECT, null, null);
        Message<byte[]> disconnect = frame(StompCommand.DISCONNECT, null, null);
        Message<byte[]> unsubscribe = frame(StompCommand.UNSUBSCRIBE, player, null);
        Message<?> heartbeat = MessageBuilder.createMessage(new byte[0], StompHeaderAccessor.createForHeartbeat().getMessageHeaders());

        assertThat(interceptor.preSend(connect, channel)).isSameAs(connect);
        assertThat(interceptor.preSend(stomp, channel)).isSameAs(stomp);
        assertThat(interceptor.preSend(disconnect, channel)).isSameAs(disconnect);
        assertThat(interceptor.preSend(unsubscribe, channel)).isSameAs(unsubscribe);
        assertThat(interceptor.preSend(heartbeat, channel)).isSameAs(heartbeat);
        verify(sockets, never()).markForClose(SOCKET);

        assertThatThrownBy(() -> interceptor.preSend(anonymousConnect, channel)).isInstanceOf(MessageDeliveryException.class);
        verify(sockets).markForClose(SOCKET);
    }

    // U15: goes red when accessor.getUser() is cast to NrPrincipal directly (the wrapped principal would be unknown).
    @Test
    void U15_subscribe_ofAnAuthenticationUser_isAuthorisedWithTheUnwrappedPrincipal() {
        String destination = "/user/queue/player";
        Message<byte[]> subscribe = frame(StompCommand.SUBSCRIBE, new TestingAuthenticationToken(player, ""), destination);
        when(authorizer.mayAccess(player, destination)).thenReturn(true);

        assertThat(interceptor.preSend(subscribe, channel)).isSameAs(subscribe);

        verify(authorizer).mayAccess(player, destination);
        verify(sockets, never()).markForClose(SOCKET);
    }
}
