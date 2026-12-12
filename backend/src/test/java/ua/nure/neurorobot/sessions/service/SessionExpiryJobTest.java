package ua.nure.neurorobot.sessions.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.repository.GameSessionRepository;

/** Rows U19 and U35: the expiry job. */
class SessionExpiryJobTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    private static final List<SessionStatus> LIVE = List.of(SessionStatus.LOBBY, SessionStatus.ACTIVE);

    private final GameSessionRepository sessions = mock(GameSessionRepository.class);
    private final SessionCommandPipeline pipeline = mock(SessionCommandPipeline.class);
    private final SessionClock clock = mock(SessionClock.class);
    private final SessionExpiryJob job = new SessionExpiryJob(sessions, pipeline, clock);

    private final UUID first = UUID.randomUUID();
    private final UUID second = UUID.randomUUID();
    private final UUID third = UUID.randomUUID();

    // red when: an exception of one session escapes the loop (the third session is never tried), or the count is wrong
    // (a session that is no longer due, or one that failed, is counted)
    @Test
    void U19_expireDue_oneFailingIdDoesNotStopTheLoop_countOfCancelledIsReturned() {
        when(clock.now()).thenReturn(NOW);
        when(sessions.findExpiredIds(LIVE, NOW)).thenReturn(List.of(first, second, third));
        when(pipeline.expire(first)).thenReturn(true);
        when(pipeline.expire(second)).thenThrow(new IllegalStateException("boom"));
        when(pipeline.expire(third)).thenReturn(false);

        int expired = job.expireDue();

        assertThat(expired).isEqualTo(1);
        verify(pipeline).expire(first);
        verify(pipeline).expire(second);
        verify(pipeline).expire(third);

        when(pipeline.expire(third)).thenReturn(true);
        assertThat(job.expireDue()).isEqualTo(2);
    }

    // red when: run() lets the failure of the query escape to the scheduler, or does nothing when sessions are due
    @Test
    void U35_run_swallowsAFailureAndExpiresWhatIsDue() {
        when(clock.now()).thenReturn(NOW);
        when(sessions.findExpiredIds(LIVE, NOW)).thenReturn(List.of(first)).thenReturn(List.of())
                .thenThrow(new IllegalStateException("db down"));
        when(pipeline.expire(first)).thenReturn(true);

        job.run();
        verify(pipeline).expire(first);

        job.run();
        verify(pipeline, times(1)).expire(any(UUID.class));

        job.run();
        verify(pipeline, times(1)).expire(any(UUID.class));
    }
}
