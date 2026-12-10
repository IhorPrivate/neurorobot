package ua.nure.neurorobot.events;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import ua.nure.neurorobot.events.api.LeaderboardChanged;
import ua.nure.neurorobot.events.api.SessionStarted;
import ua.nure.neurorobot.events.service.EventService;
import ua.nure.neurorobot.events.service.GameEventRecord;
import ua.nure.neurorobot.infra.maintenance.ExpiredSessionPurgeJob;
import ua.nure.neurorobot.support.AbstractIT;
import ua.nure.neurorobot.support.SessionFixture;

/**
 * The journal of the module {@code events} on real PostgreSQL: a published domain event is stored in the
 * publisher's transaction with the type and actor of architecture section c.6, and disappears with a rollback.
 * Also proves that {@code jsonb} columns are written and read through the application's JSON mapper, and that the
 * purge of expired sessions removes their rows.
 */
class EventJournalIT extends AbstractIT {

    private static final Instant AT = Instant.parse("2026-12-10T10:00:00Z");

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ApplicationEventPublisher publisher;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private EventService eventService;

    @Autowired
    private ExpiredSessionPurgeJob purgeJob;

    private SessionFixture fixture;

    @BeforeEach
    void createSession() {
        fixture = SessionFixture.create(jdbc, Instant.now().plus(4, ChronoUnit.HOURS));
    }

    @AfterEach
    void deleteSession() {
        fixture.delete(jdbc);
    }

    @Test
    void publishedEvents_areStoredInThePublishersTransaction() {
        UUID sessionId = fixture.sessionId();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            publisher.publishEvent(new SessionStarted(sessionId, fixture.adminId(), 1, AT));
            publisher.publishEvent(new LeaderboardChanged(sessionId, 1, false, AT));
        });

        List<GameEventRecord> events = eventService.query(sessionId, 0, 10);

        assertThat(events).extracting(GameEventRecord::eventType).containsExactly("session_started", "leaderboard_changed");
        assertThat(events).extracting(GameEventRecord::actor).containsExactly("ADMIN", "SYSTEM");
        assertThat(events.get(0).participantId()).isNull();
        assertThat(events.get(0).createdAt()).isEqualTo(AT);
        assertThat(events.get(0).payloadJson()).contains("sessionVersion").contains(sessionId.toString());
        assertThat(events.get(0).id()).isLessThan(events.get(1).id());
        assertThat(eventService.aggregate(sessionId)).containsEntry("session_started", 1L).containsEntry("leaderboard_changed", 1L);
    }

    @Test
    void query_returnsOnlyEventsAfterTheGivenIdUpToTheLimit() {
        UUID sessionId = fixture.sessionId();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            for (int version = 1; version <= 3; version++) {
                publisher.publishEvent(new LeaderboardChanged(sessionId, version, false, AT));
            }
        });
        List<GameEventRecord> all = eventService.query(sessionId, 0, 10);

        assertThat(all).hasSize(3);
        assertThat(eventService.query(sessionId, all.get(0).id(), 10)).hasSize(2);
        assertThat(eventService.query(sessionId, 0, 2)).hasSize(2);
    }

    @Test
    void rolledBackTransaction_storesNothing() {
        UUID sessionId = fixture.sessionId();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            publisher.publishEvent(new SessionStarted(sessionId, fixture.adminId(), 1, AT));
            status.setRollbackOnly();
        });

        assertThat(eventService.query(sessionId, 0, 10)).isEmpty();
    }

    @Test
    void journalRows_cannotBeUpdated() {
        UUID sessionId = fixture.sessionId();
        new TransactionTemplate(transactionManager).executeWithoutResult(
                status -> publisher.publishEvent(new LeaderboardChanged(sessionId, 1, false, AT)));

        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> jdbc.update("UPDATE game_events SET actor = 'ADMIN' WHERE session_id = ?", sessionId))
                .hasMessageContaining("append-only");
    }

    @Test
    void purge_deletesOnlySessionsPastTheRetention() {
        SessionFixture expired = SessionFixture.create(jdbc, Instant.now().minus(3, ChronoUnit.DAYS));
        try {
            new TransactionTemplate(transactionManager).executeWithoutResult(
                    status -> publisher.publishEvent(new LeaderboardChanged(expired.sessionId(), 1, false, AT)));

            int purged = purgeJob.purgeExpiredSessions();

            assertThat(purged).isGreaterThanOrEqualTo(1);
            assertThat(count("game_sessions", expired.sessionId())).isZero();
            assertThat(eventService.query(expired.sessionId(), 0, 10)).isEmpty();
            assertThat(count("game_sessions", fixture.sessionId())).isEqualTo(1);
        } finally {
            expired.delete(jdbc);
        }
    }

    private int count(String table, UUID sessionId) {
        Integer rows = jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE id = ?", Integer.class, sessionId);
        return rows == null ? 0 : rows;
    }
}
