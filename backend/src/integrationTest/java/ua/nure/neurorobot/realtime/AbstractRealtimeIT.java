package ua.nure.neurorobot.realtime;

import org.springframework.messaging.simp.stomp.StompHeaders;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.auth.service.AdminPrincipal;
import ua.nure.neurorobot.auth.service.NrPrincipal;
import ua.nure.neurorobot.auth.service.ParticipantPrincipal;
import ua.nure.neurorobot.auth.service.ScreenPrincipal;
import ua.nure.neurorobot.realtime.RealtimeItConfig.AfterCommitCollector;
import ua.nure.neurorobot.realtime.RealtimeItConfig.FakeTokenAuthenticators;
import ua.nure.neurorobot.realtime.RealtimeItConfig.SubscribeCollector;
import ua.nure.neurorobot.realtime.RealtimeItConfig.TxProbe;
import ua.nure.neurorobot.realtime.StompTestClient.Frame;
import ua.nure.neurorobot.realtime.service.Audience;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;
import ua.nure.neurorobot.scores.service.QuietLeaderboardConfig;
import ua.nure.neurorobot.sessions.service.DefaultSessionAccessResolver;
import ua.nure.neurorobot.sessions.service.DefaultSessionQuery;
import ua.nure.neurorobot.sessions.service.SessionWorld;
import ua.nure.neurorobot.support.AbstractIT;
import ua.nure.neurorobot.support.SessionFixture;

/**
 * Base of the realtime integration tests. It alone adds the test configuration and the two mocked ports, so that all
 * of them share one extra application context. Every test gets a session with real rows (the journal of presence
 * events has foreign keys), fresh principals and fake tokens; clients are closed after each test.
 */
@Import({RealtimeItConfig.class, QuietLeaderboardConfig.class})
public abstract class AbstractRealtimeIT extends AbstractIT {

    /** Payload of the test events. */
    public record ProbeData(String text, int number) {
    }

    protected static final JsonMapper JSON = JsonMapper.builder().build();

    /** Upper bound of every wait for something that must happen, in seconds. */
    protected static final long WAIT = 10;

    @MockitoBean
    protected DefaultSessionQuery versions;

    @MockitoBean
    protected DefaultSessionAccessResolver access;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected FakeTokenAuthenticators tokens;

    @Autowired
    protected TxProbe probe;

    @Autowired
    protected AfterCommitCollector presence;

    @Autowired
    protected SubscribeCollector subscriptions;

    @Autowired
    protected RealtimePublisher publisher;

    @Value("${neurorobot.public-base-url}")
    private String publicBaseUrl;

    private final List<StompTestClient> clients = new CopyOnWriteArrayList<>();

    /** The session of the test, with its rows. */
    protected SessionFixture fixture;

    @BeforeEach
    void createFixture() {
        fixture = SessionFixture.create(jdbc, Instant.now().plus(4, ChronoUnit.HOURS));
        when(versions.world(any())).thenReturn(new SessionWorld(fixture.worldKey(), "1.0.0", 42L));
    }

    @AfterEach
    void closeClientsAndDeleteFixture() {
        clients.forEach(StompTestClient::close);
        clients.clear();
        fixture.delete(jdbc);
    }

    /** A participant of the test session, with a row in {@code participants}. */
    protected ParticipantPrincipal newParticipant() {
        UUID participantId = UUID.randomUUID();
        String alias = "p" + participantId.toString().substring(0, 8);
        jdbc.update("INSERT INTO participants (id, session_id, alias, robot_name, join_command_id) VALUES (?, ?, ?, ?, ?)",
                participantId, fixture.sessionId(), alias, "Bolt", UUID.randomUUID());
        // a joined participant always has its state row (the join writes both in one transaction); presence publication reads it
        jdbc.update("INSERT INTO participant_state (participant_id) VALUES (?)", participantId);
        return new ParticipantPrincipal(participantId, fixture.sessionId());
    }

    /** The only accepted origin: scheme, host and port of {@code neurorobot.public-base-url}. */
    protected String origin() {
        URI base = URI.create(publicBaseUrl.trim());
        return base.getScheme() + "://" + base.getRawAuthority();
    }

    /** WebSocket address of the running application. */
    protected String wsUrl(String query) {
        return "ws://localhost:" + uri("/").getPort() + "/ws" + query;
    }

    private static String roleOf(NrPrincipal principal) {
        return switch (principal) {
            case ParticipantPrincipal p -> "player";
            case AdminPrincipal a -> "admin";
            case ScreenPrincipal s -> "screen";
        };
    }

    /** Connects a STOMP client as the principal with a fresh fake token and the public origin. */
    protected StompTestClient connect(NrPrincipal principal) throws Exception {
        String role = roleOf(principal);
        String token = tokens.issue(principal);
        StompTestClient client = StompTestClient.connect(wsUrl("?role=" + role), "nr_" + role + "=" + token, origin());
        clients.add(client);
        return client;
    }

    /**
     * Opens the WebSocket handshake with the JDK client and returns the HTTP status of the answer.
     *
     * @param query        for example {@code ?role=player}, or an empty string
     * @param cookie       value of the {@code Cookie} header, or null
     * @param originHeader value of the {@code Origin} header, or null
     * @return 101 when the handshake succeeded, otherwise the status of the refusal
     */
    protected int handshakeStatus(String query, String cookie, String originHeader) throws Exception {
        WebSocket.Builder builder = http.newWebSocketBuilder().subprotocols("v12.stomp");
        if (cookie != null) {
            builder.header("Cookie", cookie);
        }
        if (originHeader != null) {
            builder.header("Origin", originHeader);
        }
        try {
            WebSocket socket = builder.buildAsync(URI.create(wsUrl(query)), new WebSocket.Listener() {
            }).get(WAIT, TimeUnit.SECONDS);
            socket.abort();
            return 101;
        } catch (ExecutionException e) {
            if (e.getCause() instanceof WebSocketHandshakeException refusal) {
                return refusal.getResponse().statusCode();
            }
            throw e;
        }
    }

    /**
     * Subscribes and waits until the subscription is live. The server confirms a SUBSCRIBE before the broker may have
     * registered it, so probe messages are published until one arrives; the probes are drained before returning.
     */
    protected BlockingQueue<Frame> subscribe(StompTestClient client, NrPrincipal principal, String destination)
            throws InterruptedException {
        BlockingQueue<Frame> frames = client.subscribe(destination);
        assertThat(subscriptions.await(principal.getName(), destination, WAIT, TimeUnit.SECONDS))
                .as("subscription to " + destination + " accepted").isTrue();
        RealtimeMessage probe = probeFor(principal, destination);
        boolean live = false;
        for (int attempt = 0; attempt < 50 && !live; attempt++) {
            publisher.publishAfterCommit(probe);
            live = frames.poll(200, TimeUnit.MILLISECONDS) != null;
        }
        assertThat(live).as("subscription to " + destination + " live").isTrue();
        while (frames.poll(300, TimeUnit.MILLISECONDS) != null) {
            // drain the remaining probes
        }
        return frames;
    }

    private static RealtimeMessage probeFor(NrPrincipal principal, String destination) {
        ProbeData data = new ProbeData("probe", -1);
        if (principal instanceof ParticipantPrincipal player && destination.startsWith("/user/")) {
            return new RealtimeMessage(player.sessionId(), Set.of(Audience.PLAYER), player.participantId(), "it.probe", data);
        }
        UUID sessionId = UUID.fromString(destination.substring(destination.indexOf('.') + 1));
        Audience audience = destination.startsWith("/topic/admin.") ? Audience.ADMIN
                : destination.startsWith("/topic/screen.") ? Audience.SCREEN : Audience.SESSION;
        return new RealtimeMessage(sessionId, Set.of(audience), null, "it.probe", data);
    }

    /** A message with a test payload. */
    protected static RealtimeMessage message(UUID sessionId, Set<Audience> audiences, UUID participantId, String type, Object data) {
        return new RealtimeMessage(sessionId, audiences, participantId, type, data);
    }

    protected static String uniqueType() {
        return "it.event." + UUID.randomUUID();
    }

    /** The next frame of a subscription; fails when none arrives in time. */
    protected static Frame next(BlockingQueue<Frame> frames) throws InterruptedException {
        Frame frame = frames.poll(WAIT, TimeUnit.SECONDS);
        assertThat(frame).as("a frame within " + WAIT + " s").isNotNull();
        return frame;
    }

    /** Nothing arrives within one second. */
    protected static void assertNothing(BlockingQueue<Frame> frames) throws InterruptedException {
        assertThat(frames.poll(1, TimeUnit.SECONDS)).as("no frame").isNull();
    }

    /**
     * What production guarantees for a refused frame: the socket is closed and nothing of the refused destination is
     * delivered. The ERROR frame is best effort (Spring can lose it when another write to the socket is in flight),
     * so it is checked only when it arrived: it must then say "Access denied".
     *
     * @param refused the queue of the refused subscription, or null for a refused SEND (the caller checks its effect)
     */
    protected static void assertRefusedAndClosed(StompTestClient client, BlockingQueue<Frame> refused) throws InterruptedException {
        assertThat(client.awaitClosed(WAIT, TimeUnit.SECONDS)).as("socket closed").isTrue();
        // A frame written before the close arrives before it; the short wait only covers the client's own thread hand-off.
        StompHeaders error = client.awaitError(1, TimeUnit.SECONDS);
        if (error != null) {
            assertThat(error.getFirst("message")).as("ERROR frame message").contains("Access denied");
        }
        if (refused != null) {
            assertThat(refused.poll(0, TimeUnit.SECONDS)).as("message delivered on the refused destination").isNull();
        }
    }

    /** The JSON body of a frame as a map. */
    @SuppressWarnings("unchecked")
    protected static Map<String, Object> json(Frame frame) {
        return JSON.readValue(frame.body(), Map.class);
    }
}
