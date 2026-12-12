package ua.nure.neurorobot.sessions.service;

import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.repository.GameSessionRepository;

/**
 * Cancels LOBBY and ACTIVE sessions whose {@code expires_at} has passed (architecture d.1, control event EXPIRE), which
 * frees the one-live-session slot of the teacher. The purge job of {@code infra} deletes the rows later.
 */
@Component
public class SessionExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(SessionExpiryJob.class);

    private final GameSessionRepository sessions;
    private final SessionCommandPipeline pipeline;
    private final SessionClock clock;

    /**
     * @param sessions session rows
     * @param pipeline cancels one session in its own transaction
     * @param clock    time source
     */
    public SessionExpiryJob(GameSessionRepository sessions, SessionCommandPipeline pipeline, SessionClock clock) {
        this.sessions = sessions;
        this.pipeline = pipeline;
        this.clock = clock;
    }

    /** Runs every {@code neurorobot.purge.interval}; a failure is logged and the next run tries again. */
    @Scheduled(initialDelayString = "${neurorobot.purge.interval}", fixedDelayString = "${neurorobot.purge.interval}")
    public void run() {
        try {
            int expired = expireDue();
            if (expired > 0) {
                log.info("Expired {} session(s)", expired);
            }
        } catch (RuntimeException exception) {
            log.warn("Expiry of sessions failed", exception);
        }
    }

    /**
     * Cancels every due session; a failure of one is logged and the others go on.
     *
     * @return the number of sessions cancelled
     */
    public int expireDue() {
        List<UUID> due = sessions.findExpiredIds(List.of(SessionStatus.LOBBY, SessionStatus.ACTIVE), clock.now());
        int expired = 0;
        for (UUID id : due) {
            try {
                if (pipeline.expire(id)) {
                    expired++;
                }
            } catch (RuntimeException exception) {
                log.warn("Expiry of session {} failed", id, exception);
            }
        }
        return expired;
    }
}
