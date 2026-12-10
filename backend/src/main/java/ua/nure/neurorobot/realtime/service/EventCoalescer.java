package ua.nure.neurorobot.realtime.service;

import java.time.Clock;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Component;

/**
 * Keeps the latest pending message per key and flushes it once, {@code windowMs} after the first one arrived,
 * on the application {@code taskScheduler}. The session version is read at the flush.
 */
@Component
public class EventCoalescer {

    private final ThreadPoolTaskScheduler scheduler;
    private final StompEventSender sender;
    private final SessionVersionSource versions;
    private final Clock clock;
    private final ConcurrentHashMap<String, RealtimeMessage> pending = new ConcurrentHashMap<>();

    /**
     * @param scheduler the {@code taskScheduler} bean (never the heart-beat scheduler)
     * @param sender    sends the flushed message
     * @param versions  source of the session version stamped at the flush
     * @param clock     time source of the flush instant
     */
    public EventCoalescer(@Qualifier("taskScheduler") ThreadPoolTaskScheduler scheduler, StompEventSender sender,
                          SessionVersionSource versions, Clock clock) {
        this.scheduler = scheduler;
        this.sender = sender;
        this.versions = versions;
        this.clock = clock;
    }

    /**
     * Queues the message; it replaces a pending message of the same key.
     *
     * @param key      coalescing key
     * @param windowMs window in milliseconds, positive
     * @param message  the message to deliver at the end of the window
     */
    public void offer(String key, long windowMs, RealtimeMessage message) {
        if (pending.put(key, message) == null) {
            scheduler.schedule(() -> flush(key), clock.instant().plusMillis(windowMs));
        }
    }

    private void flush(String key) {
        RealtimeMessage message = pending.remove(key);
        if (message != null) {
            sender.send(message, versions.currentVersion(message.sessionId()));
        }
    }
}
