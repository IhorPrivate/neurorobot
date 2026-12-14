package ua.nure.neurorobot.realtime;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import jakarta.websocket.ContainerProvider;
import jakarta.websocket.WebSocketContainer;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

/**
 * A real STOMP client for the integration tests: connects with the cookie and the origin of the test, collects the
 * frames of every subscription (raw text) and records ERROR frames and the close of the socket. Every wait is bounded.
 */
public final class StompTestClient implements AutoCloseable {

    private static final long WAIT_SECONDS = 10;

    /** One MESSAGE frame: its headers and the body as text. */
    public record Frame(StompHeaders headers, String body) {
    }

    /** The client container reads 8 KiB per text message by default: a table of 20 pupils is larger and closes the socket. */
    private static final int CLIENT_BUFFER_BYTES = 256 * 1024;

    private final WebSocketStompClient client = newClient();
    private final CompletableFuture<StompHeaders> connected = new CompletableFuture<>();
    private final CompletableFuture<Throwable> closed = new CompletableFuture<>();
    private final BlockingQueue<StompHeaders> errors = new LinkedBlockingQueue<>();
    private volatile StompSession session;

    private static WebSocketStompClient newClient() {
        WebSocketContainer container = ContainerProvider.getWebSocketContainer();
        container.setDefaultMaxTextMessageBufferSize(CLIENT_BUFFER_BYTES);
        WebSocketStompClient stomp = new WebSocketStompClient(new StandardWebSocketClient(container));
        stomp.setInboundMessageSizeLimit(CLIENT_BUFFER_BYTES);
        return stomp;
    }

    private StompTestClient() {
        // the default SimpleMessageConverter turns any body into text, whatever its content-type
    }

    /**
     * Opens the socket and waits for the CONNECTED frame.
     *
     * @param url    {@code ws://localhost:<port>/ws?role=<role>}
     * @param cookie value of the {@code Cookie} header
     * @param origin value of the {@code Origin} header
     * @return the connected client
     */
    public static StompTestClient connect(String url, String cookie, String origin) throws Exception {
        StompTestClient result = new StompTestClient();
        WebSocketHttpHeaders handshake = new WebSocketHttpHeaders();
        handshake.add(HttpHeaders.COOKIE, cookie);
        handshake.setOrigin(origin);
        result.client.connectAsync(url, handshake, new StompHeaders(), result.new Handler())
                .whenComplete((stompSession, failure) -> {
                    if (failure != null) {
                        result.connected.completeExceptionally(failure);
                        result.closed.complete(failure);
                    }
                });
        try {
            result.connected.get(WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            result.close();
            throw e;
        }
        return result;
    }

    /** @return the headers of the CONNECTED frame */
    public StompHeaders connectedHeaders() throws Exception {
        return connected.get(WAIT_SECONDS, TimeUnit.SECONDS);
    }

    /** Subscribes without waiting; the frames of the destination arrive in the returned queue. */
    public BlockingQueue<Frame> subscribe(String destination) {
        BlockingQueue<Frame> frames = new LinkedBlockingQueue<>();
        session.subscribe(destination, new Collector(frames));
        return frames;
    }

    /** Subscribes with a padding header, so that the SUBSCRIBE frame is {@code paddingBytes} bytes larger. */
    public BlockingQueue<Frame> subscribePadded(String destination, int paddingBytes) {
        BlockingQueue<Frame> frames = new LinkedBlockingQueue<>();
        StompHeaders headers = new StompHeaders();
        headers.setDestination(destination);
        headers.add("x-padding", "a".repeat(paddingBytes));
        session.subscribe(headers, new Collector(frames));
        return frames;
    }

    /** Sends a SEND frame (which the server must refuse). */
    public void send(String destination, String body) {
        session.send(destination, body.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    /** @return the headers of the next ERROR frame, or null when none came in time */
    public StompHeaders awaitError(long timeout, TimeUnit unit) throws InterruptedException {
        return errors.poll(timeout, unit);
    }

    /** @return true when the socket closed within the time */
    public boolean awaitClosed(long timeout, TimeUnit unit) throws InterruptedException {
        try {
            closed.get(timeout, unit);
            return true;
        } catch (TimeoutException e) {
            return false;
        } catch (java.util.concurrent.ExecutionException e) {
            throw new IllegalStateException(e);
        }
    }

    /** @return true while the socket has not been seen closed */
    public boolean isConnected() {
        return !closed.isDone() && session != null && session.isConnected();
    }

    @Override
    public void close() {
        StompSession current = session;
        try {
            if (current != null && current.isConnected()) {
                current.disconnect();
            }
        } catch (RuntimeException ignored) {
            // already closed
        }
        try {
            client.stop();
        } catch (RuntimeException ignored) {
            // nothing left to stop
        }
    }

    private final class Handler extends StompSessionHandlerAdapter {

        @Override
        public void afterConnected(StompSession stompSession, StompHeaders connectedHeaders) {
            session = stompSession;
            connected.complete(connectedHeaders);
        }

        @Override
        public java.lang.reflect.Type getPayloadType(StompHeaders headers) {
            return byte[].class;
        }

        @Override
        public void handleFrame(StompHeaders headers, Object payload) {
            errors.add(headers);
        }

        @Override
        public void handleException(StompSession stompSession, org.springframework.messaging.simp.stomp.StompCommand command,
                StompHeaders headers, byte[] payload, Throwable exception) {
            System.err.println("StompTestClient: frame " + command + " " + headers + " not handled: " + exception);
        }

        @Override
        public void handleTransportError(StompSession stompSession, Throwable exception) {
            connected.completeExceptionally(exception);
            closed.complete(exception);
        }
    }

    private static final class Collector implements StompFrameHandler {

        private final BlockingQueue<Frame> frames;

        private Collector(BlockingQueue<Frame> frames) {
            this.frames = frames;
        }

        @Override
        public java.lang.reflect.Type getPayloadType(StompHeaders headers) {
            return byte[].class;
        }

        @Override
        public void handleFrame(StompHeaders headers, Object payload) {
            frames.add(new Frame(headers, payload == null ? "" : new String((byte[]) payload, java.nio.charset.StandardCharsets.UTF_8)));
        }
    }
}
