package ua.nure.neurorobot.scores.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static ua.nure.neurorobot.scores.service.ScoresTestData.NOW;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.RejectedExecutionException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import ua.nure.neurorobot.events.api.LeaderboardChanged;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.realtime.service.Audience;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;
import ua.nure.neurorobot.scores.dto.LeaderboardView;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.service.SessionLeaderboardStore;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionState;

/** Rows T20 to T22: the debounce of the live publication and the flush. */
class LeaderboardPublisherTest {

    private final ThreadPoolTaskScheduler scheduler = mock(ThreadPoolTaskScheduler.class);
    private final PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
    private final TransactionStatus status = mock(TransactionStatus.class);
    private final SessionQuery sessions = mock(SessionQuery.class);
    private final SessionLeaderboardStore store = mock(SessionLeaderboardStore.class);
    private final LeaderboardAssembler assembler = mock(LeaderboardAssembler.class);
    private final RealtimePublisher realtime = mock(RealtimePublisher.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final LeaderboardPublisher publisher = new LeaderboardPublisher(scheduler, transactionManager, sessions, store,
            assembler, realtime, events, Clock.fixed(NOW, ZoneOffset.UTC));

    private final UUID sessionId = UUID.randomUUID();

    private final ArgumentCaptor<Runnable> task = ArgumentCaptor.forClass(Runnable.class);
    private final ArgumentCaptor<Instant> at = ArgumentCaptor.forClass(Instant.class);

    @AfterEach
    void clearTransaction() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private void inTransaction(Runnable work, boolean commit) {
        TransactionSynchronizationManager.initSynchronization();
        work.run();
        List<TransactionSynchronization> synchronizations = new ArrayList<>(TransactionSynchronizationManager.getSynchronizations());
        TransactionSynchronizationManager.clearSynchronization();
        for (TransactionSynchronization synchronization : synchronizations) {
            if (commit) {
                synchronization.afterCommit();
            }
            synchronization.afterCompletion(commit ? TransactionSynchronization.STATUS_COMMITTED : TransactionSynchronization.STATUS_ROLLED_BACK);
        }
    }

    private void answerWithTransaction() {
        when(transactionManager.getTransaction(any())).thenReturn(status);
    }

    private static LeaderboardView table(UUID id, long version, int stage) {
        return ScoresTestData.view(id, version, false, stage,
                List.of(ScoresTestData.overallRow(1, UUID.randomUUID(), "Ann", 2, "50.000")), List.of(), List.of());
    }

    @Test
    @DisplayName("T20 requestPublication: nothing before the commit, one schedule at now + 500 ms after it, none for a second request of the window or a rollback, at once without a transaction")
    void requestPublication_debouncesAfterCommit() {
        // red when a flush is scheduled on every request (the second request of the window would schedule again)
        inTransaction(() -> {
            publisher.requestPublication(sessionId);
            verify(scheduler, never()).schedule(any(Runnable.class), any(Instant.class));
        }, true);

        verify(scheduler, times(1)).schedule(task.capture(), at.capture());
        assertThat(at.getValue()).isEqualTo(NOW.plusMillis(LeaderboardPublisher.WINDOW_MS));
        assertThat(LeaderboardPublisher.WINDOW_MS).isEqualTo(500L);

        inTransaction(() -> publisher.requestPublication(sessionId), true);
        verify(scheduler, times(1)).schedule(any(Runnable.class), any(Instant.class));

        UUID rolledBack = UUID.randomUUID();
        inTransaction(() -> publisher.requestPublication(rolledBack), false);
        verify(scheduler, times(1)).schedule(any(Runnable.class), any(Instant.class));

        UUID plain = UUID.randomUUID();
        publisher.requestPublication(plain);
        verify(scheduler, times(2)).schedule(any(Runnable.class), any(Instant.class));
        publisher.requestPublication(plain);
        verify(scheduler, times(2)).schedule(any(Runnable.class), any(Instant.class));
    }

    @Test
    @DisplayName("T21 publishNow: a FINISHED or CANCELLED session sends nothing and takes no version; a final table after the increment rolls back and sends nothing; otherwise one leaderboard.updated to SCREEN and ADMIN and one LeaderboardChanged")
    void publishNow_stepsOneToFive() {
        // red when the check for a stored final table (step 4) is skipped: the rollback case would publish
        answerWithTransaction();
        for (SessionStatus closed : List.of(SessionStatus.FINISHED, SessionStatus.CANCELLED)) {
            when(sessions.state(sessionId)).thenReturn(new SessionState(closed, 3, false, 5));
            assertThat(publisher.publishNow(sessionId)).as(closed.name()).isFalse();
        }
        verify(store, never()).nextLeaderboardVersion(any());
        verifyNoInteractions(realtime, events);

        when(sessions.state(sessionId)).thenReturn(new SessionState(SessionStatus.ACTIVE, 2, false, 5));
        when(assembler.build(sessionId, 0L, false, new SessionState(SessionStatus.ACTIVE, 2, false, 5))).thenReturn(table(sessionId, 0, 2));
        when(store.nextLeaderboardVersion(sessionId)).thenReturn(4L);
        when(store.finalLeaderboard(sessionId)).thenReturn(Optional.of("{}"));

        assertThat(publisher.publishNow(sessionId)).isFalse();

        verify(status).setRollbackOnly();
        verifyNoInteractions(realtime, events);

        when(store.finalLeaderboard(sessionId)).thenReturn(Optional.empty());
        when(store.nextLeaderboardVersion(sessionId)).thenReturn(6L);

        assertThat(publisher.publishNow(sessionId)).isTrue();

        ArgumentCaptor<RealtimeMessage> message = ArgumentCaptor.forClass(RealtimeMessage.class);
        verify(realtime, times(1)).publishAfterCommit(message.capture());
        RealtimeMessage sent = message.getValue();
        assertThat(sent.sessionId()).isEqualTo(sessionId);
        assertThat(sent.audiences()).isEqualTo(Set.of(Audience.SCREEN, Audience.ADMIN));
        assertThat(sent.participantId()).isNull();
        assertThat(sent.type()).isEqualTo("leaderboard.updated");
        LeaderboardView view = (LeaderboardView) sent.data();
        assertThat(view.version()).isEqualTo(6L);
        assertThat(view.finalTable()).isFalse();
        assertThat(view.preliminary()).isTrue();
        assertThat(view.stage()).isEqualTo(2);
        assertThat(view.overall()).hasSize(1);
        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(events, times(1)).publishEvent(event.capture());
        assertThat(event.getValue()).isEqualTo(new LeaderboardChanged(sessionId, 6L, false, NOW));
        ArgumentCaptor<TransactionDefinition> definition = ArgumentCaptor.forClass(TransactionDefinition.class);
        verify(transactionManager, atLeastOnce()).getTransaction(definition.capture());
        assertThat(definition.getValue().getPropagationBehavior()).isEqualTo(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Test
    @DisplayName("T22 the scheduled task swallows SESSION_NOT_FOUND, other ApiExceptions and any RuntimeException, and clears the pending mark first, so a request during the flush schedules again")
    void scheduledTask_swallowsFailures_clearsTheMarkFirst() {
        // red when the pending mark is cleared after the transaction (the request made during the flush would be lost)
        answerWithTransaction();
        publisher.requestPublication(sessionId);
        verify(scheduler, times(1)).schedule(task.capture(), any(Instant.class));
        when(sessions.state(sessionId)).thenAnswer(invocation -> {
            publisher.requestPublication(sessionId);
            throw new ApiException(ProblemCode.SESSION_NOT_FOUND, "Session not found.");
        });

        task.getValue().run();

        verify(scheduler, times(2)).schedule(task.capture(), any(Instant.class));

        doThrow(new ApiException(ProblemCode.FORBIDDEN, "no")).when(sessions).state(sessionId);
        task.getValue().run();
        publisher.requestPublication(sessionId);
        verify(scheduler, times(3)).schedule(task.capture(), any(Instant.class));

        doThrow(new IllegalStateException("boom")).when(sessions).state(sessionId);
        task.getValue().run();
        publisher.requestPublication(sessionId);
        verify(scheduler, times(4)).schedule(task.capture(), any(Instant.class));

        UUID refused = UUID.randomUUID();
        doThrow(new RejectedExecutionException("full")).when(scheduler).schedule(any(Runnable.class), any(Instant.class));
        publisher.requestPublication(refused);
        doReturn(null).when(scheduler).schedule(any(Runnable.class), any(Instant.class));
        publisher.requestPublication(refused);
        verify(scheduler, times(6)).schedule(any(Runnable.class), any(Instant.class));
    }
}
