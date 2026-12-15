package ua.nure.neurorobot.realtime.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Answers.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.withSettings;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;

/** Row U16. */
class StompConfigTest {

    private final InboundAccessInterceptor interceptor = mock(InboundAccessInterceptor.class);
    private final TrackingHandlerDecoratorFactory decorators = mock(TrackingHandlerDecoratorFactory.class);
    private final StompConfig config = new StompConfig(null, interceptor, decorators);

    // U16: goes red when RejectSendInterceptor is registered, the decorator factory is skipped, the 64 KiB limit is lost,
    // or originOf keeps the path.
    @Test
    void U16_registersInterceptorAndDecorator_originOfKeepsSchemeHostAndPort() {
        ChannelRegistration channel = mock(ChannelRegistration.class);
        WebSocketTransportRegistration transport = mock(WebSocketTransportRegistration.class, withSettings().defaultAnswer(RETURNS_SELF));

        config.configureClientInboundChannel(channel);
        config.configureWebSocketTransport(transport);

        verify(channel).interceptors(interceptor);
        verify(transport).setMessageSizeLimit(64 * 1024);
        verify(transport).addDecoratorFactory(decorators);

        assertThat(StompConfig.originOf("http://localhost:5173/app/x?y=1")).isEqualTo("http://localhost:5173");
        assertThat(StompConfig.originOf("  https://nr.example.org  ")).isEqualTo("https://nr.example.org");
        assertThat(StompConfig.originOf("https://nr.example.org:8443/a")).isEqualTo("https://nr.example.org:8443");
        assertThatThrownBy(() -> StompConfig.originOf("/relative/path")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> StompConfig.originOf("http:/no-authority")).isInstanceOf(IllegalArgumentException.class);
    }
}
