package ua.nure.neurorobot.infra.maintenance;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import ua.nure.neurorobot.infra.config.NeurorobotProperties;

/**
 * Scheduled purge of expired sessions (architecture section a, module {@code infra}). Deletes every session whose
 * {@code expires_at} lies further back than the configured retention; all rows that belong to the session disappear
 * through {@code ON DELETE CASCADE}. Sessions are cancelled at their expiry by the sessions module; this job only
 * removes old data.
 */
@Component
public class ExpiredSessionPurgeJob {

    private static final Logger log = LoggerFactory.getLogger(ExpiredSessionPurgeJob.class);

    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;
    private final NeurorobotProperties properties;

    /**
     * @param jdbcTemplate database access
     * @param clock        the application clock
     * @param properties   retention and interval
     */
    public ExpiredSessionPurgeJob(JdbcTemplate jdbcTemplate, Clock clock, NeurorobotProperties properties) {
        this.jdbcTemplate = jdbcTemplate;
        this.clock = clock;
        this.properties = properties;
    }

    /** Runs the purge every {@code neurorobot.purge.interval}; a failure is logged and the next run tries again. */
    @Scheduled(initialDelayString = "${neurorobot.purge.interval}", fixedDelayString = "${neurorobot.purge.interval}")
    public void run() {
        try {
            int purged = purgeExpiredSessions();
            if (purged > 0) {
                log.info("Purged {} expired session(s)", purged);
            }
        } catch (RuntimeException exception) {
            log.warn("Purge of expired sessions failed", exception);
        }
    }

    /**
     * Deletes the sessions whose retention has passed.
     *
     * @return number of deleted sessions
     */
    public int purgeExpiredSessions() {
        Instant cutoff = clock.instant().minus(properties.purge().retention());
        return jdbcTemplate.update("DELETE FROM game_sessions WHERE expires_at < ?", Timestamp.from(cutoff));
    }
}
