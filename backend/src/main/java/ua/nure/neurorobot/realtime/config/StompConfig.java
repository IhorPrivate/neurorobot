package ua.nure.neurorobot.realtime.config;

import java.net.URI;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;
import org.springframework.web.socket.server.standard.ServletServerContainerFactoryBean;
import ua.nure.neurorobot.infra.config.NeurorobotProperties;
import ua.nure.neurorobot.infra.web.ApiPaths;
import ua.nure.neurorobot.realtime.service.RealtimeDestinations;

/**
 * STOMP over WebSocket as {@code docs/contracts/events.md} section 1 fixes it: endpoint {@code /ws} without SockJS,
 * only the public origin, the in-memory broker for {@code /topic} and {@code /queue}, user prefix {@code /user},
 * heart-beat 10 s both ways, publish order preserved, 64 KiB per message, inbound {@code SEND} refused.
 * Handshake authentication is the security chain's; subscription rules, socket tracking and publishing are in {@code realtime.service}.
 */
@Configuration
@EnableWebSocketMessageBroker
@EnableConfigurationProperties(NeurorobotProperties.class)
public class StompConfig implements WebSocketMessageBrokerConfigurer {

    private static final long HEARTBEAT_MS = 10_000L;
    private static final int MESSAGE_SIZE_LIMIT_BYTES = 64 * 1024;

    private final NeurorobotProperties properties;
    private final InboundAccessInterceptor inboundAccessInterceptor;
    private final TrackingHandlerDecoratorFactory trackingHandlerDecoratorFactory;

    /**
     * @param properties                      the public base URL, whose origin is the only accepted one
     * @param inboundAccessInterceptor        authorises inbound frames
     * @param trackingHandlerDecoratorFactory tracks sockets and closes refused ones
     */
    public StompConfig(NeurorobotProperties properties, InboundAccessInterceptor inboundAccessInterceptor,
                       TrackingHandlerDecoratorFactory trackingHandlerDecoratorFactory) {
        this.properties = properties;
        this.inboundAccessInterceptor = inboundAccessInterceptor;
        this.trackingHandlerDecoratorFactory = trackingHandlerDecoratorFactory;
    }

    /**
     * Raises the servlet container's WebSocket buffers (default 8 KB) to twice the STOMP limit, so the container
     * never closes a socket for a frame that the STOMP limit still allows; the STOMP limit stays the real one.
     *
     * @return the container settings, applied to the Jakarta WebSocket server container
     */
    @Bean
    ServletServerContainerFactoryBean webSocketContainer() {
        ServletServerContainerFactoryBean container = new ServletServerContainerFactoryBean();
        container.setMaxTextMessageBufferSize(2 * MESSAGE_SIZE_LIMIT_BYTES);
        container.setMaxBinaryMessageBufferSize(2 * MESSAGE_SIZE_LIMIT_BYTES);
        return container;
    }

    /**
     * Scheduler of the broker heart-beats.
     *
     * @return a single-thread scheduler
     */
    @Bean
    ThreadPoolTaskScheduler stompHeartbeatScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("nr-stomp-heartbeat-");
        return scheduler;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint(ApiPaths.WEBSOCKET).setAllowedOrigins(originOf(properties.publicBaseUrl()));
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker(RealtimeDestinations.TOPIC_PREFIX, RealtimeDestinations.QUEUE_PREFIX)
                .setHeartbeatValue(new long[] {HEARTBEAT_MS, HEARTBEAT_MS})
                .setTaskScheduler(stompHeartbeatScheduler());
        registry.setUserDestinationPrefix(RealtimeDestinations.USER_PREFIX);
        registry.setPreservePublishOrder(true);
    }

    @Override
    public void configureWebSocketTransport(WebSocketTransportRegistration registration) {
        registration.setMessageSizeLimit(MESSAGE_SIZE_LIMIT_BYTES).addDecoratorFactory(trackingHandlerDecoratorFactory);
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(inboundAccessInterceptor);
    }

    /** Scheme, host and port of a URL: the form browsers send in the {@code Origin} header. */
    static String originOf(String url) {
        URI uri = URI.create(url.trim());
        if (uri.getScheme() == null || uri.getRawAuthority() == null) {
            throw new IllegalArgumentException("neurorobot.public-base-url must be an absolute URL");
        }
        return uri.getScheme() + "://" + uri.getRawAuthority();
    }
}
