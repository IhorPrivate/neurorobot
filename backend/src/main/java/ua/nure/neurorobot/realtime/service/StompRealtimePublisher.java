package ua.nure.neurorobot.realtime.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * {@link RealtimePublisher} over the STOMP broker: sends after the caller's transaction commits, drops on rollback.
 */
@Service
public class StompRealtimePublisher implements RealtimePublisher {

    private final SessionVersionSource versions;
    private final StompEventSender sender;
    private final EventCoalescer coalescer;
    private final SocketSessionRegistry sockets;

    /**
     * @param versions  source of the session version, read in the caller's transaction
     * @param sender    sends the envelope
     * @param coalescer merges pending messages of one key
     * @param sockets   open sockets, closed on {@link #disconnect}
     */
    public StompRealtimePublisher(SessionVersionSource versions, StompEventSender sender, EventCoalescer coalescer,
                                  SocketSessionRegistry sockets) {
        this.versions = versions;
        this.sender = sender;
        this.coalescer = coalescer;
        this.sockets = sockets;
    }

    @Override
    public void publishAfterCommit(RealtimeMessage message) {
        validate(message);
        long version = versions.currentVersion(message.sessionId());
        runAfterCommit(() -> sender.send(message, version));
    }

    @Override
    public void publishCoalesced(String key, long windowMs, RealtimeMessage message) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("coalescing key is required");
        }
        if (windowMs <= 0) {
            throw new IllegalArgumentException("windowMs must be positive");
        }
        validate(message);
        runAfterCommit(() -> coalescer.offer(key, windowMs, message));
    }

    @Override
    public void disconnect(String principalName) {
        sockets.closeAll(principalName);
    }

    private static void runAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private static void validate(RealtimeMessage message) {
        if (message == null || message.sessionId() == null) {
            throw new IllegalArgumentException("sessionId is required");
        }
        if (message.type() == null || message.type().isBlank()) {
            throw new IllegalArgumentException("type is required");
        }
        if (message.audiences() == null || message.audiences().isEmpty()) {
            throw new IllegalArgumentException("at least one audience is required");
        }
        if (message.audiences().contains(Audience.PLAYER) && message.participantId() == null) {
            throw new IllegalArgumentException("participantId is required for the PLAYER audience");
        }
    }
}
