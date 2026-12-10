package ua.nure.neurorobot.realtime.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Rows U18 to U23, U28 and U34. */
class StompRealtimePublisherTest {

    private static final UUID SESSION = UUID.randomUUID();
    private static final UUID PARTICIPANT = UUID.randomUUID();

    private final SessionVersionSource versions = mock(SessionVersionSource.class);
    private final StompEventSender sender = mock(StompEventSender.class);
    private final EventCoalescer coalescer = mock(EventCoalescer.class);
    private final SocketSessionRegistry sockets = mock(SocketSessionRegistry.class);
    private final StompRealtimePublisher publisher = new StompRealtimePublisher(versions, sender, coalescer, sockets);

    @AfterEach
    void clearSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private static RealtimeMessage sessionMessage() {
        return new RealtimeMessage(SESSION, Set.of(Audience.SESSION), null, "session.paused", "d");
    }

    private static List<TransactionSynchronization> synchronizations() {
        return new ArrayList<>(TransactionSynchronizationManager.getSynchronizations());
    }

    // U18: goes red when the message is sent at the call although a transaction is active.
    @Test
    void U18_inATransaction_nothingIsSentAtCall_afterCommitSendsOnce() {
        RealtimeMessage message = sessionMessage();
        when(versions.currentVersion(SESSION)).thenReturn(4L);
        TransactionSynchronizationManager.initSynchronization();

        publisher.publishAfterCommit(message);

        verifyNoInteractions(sender);
        assertThat(synchronizations()).hasSize(1);
        synchronizations().forEach(TransactionSynchronization::afterCommit);
        synchronizations().forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));

        verify(sender, times(1)).send(message, 4L);
    }

    // U19: goes red when the message is sent in afterCompletion.
    @Test
    void U19_rolledBack_sendsNothing() {
        TransactionSynchronizationManager.initSynchronization();

        publisher.publishAfterCommit(sessionMessage());
        synchronizations().forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

        verifyNoInteractions(sender);
    }

    // U20: goes red when a synchronisation is always registered (nothing would be sent here).
    @Test
    void U20_withoutATransaction_isSentAtOnce() {
        RealtimeMessage message = new RealtimeMessage(SESSION, Set.of(Audience.SESSION, Audience.PLAYER), PARTICIPANT, "x.y", "d");
        when(versions.currentVersion(SESSION)).thenReturn(2L);

        publisher.publishAfterCommit(message);

        verify(sender).send(message, 2L);
    }

    // U21: goes red when the version is read in afterCommit (it would be 8).
    @Test
    void U21_sessionVersionIsReadAtCallTime() {
        AtomicLong current = new AtomicLong(7);
        when(versions.currentVersion(SESSION)).thenAnswer(call -> current.get());
        RealtimeMessage message = sessionMessage();
        TransactionSynchronizationManager.initSynchronization();

        publisher.publishAfterCommit(message);
        current.set(8);
        synchronizations().forEach(TransactionSynchronization::afterCommit);

        verify(sender).send(message, 7L);
    }

    // U22: goes red when any one of the checks is dropped (the call would not throw).
    @Test
    void U22_invalidMessages_throwAtCall() {
        Set<Audience> one = Set.of(Audience.SESSION);
        List<RealtimeMessage> invalid = java.util.Arrays.asList(
                null,
                new RealtimeMessage(null, one, null, "t", "d"),
                new RealtimeMessage(SESSION, one, null, null, "d"),
                new RealtimeMessage(SESSION, one, null, "  ", "d"),
                new RealtimeMessage(SESSION, null, null, "t", "d"),
                new RealtimeMessage(SESSION, Set.of(), null, "t", "d"),
                new RealtimeMessage(SESSION, Set.of(Audience.PLAYER), null, "t", "d"));

        for (RealtimeMessage message : invalid) {
            assertThatThrownBy(() -> publisher.publishAfterCommit(message)).as(String.valueOf(message))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        verifyNoInteractions(sender);
    }

    // U23: goes red when disconnect is a no-op.
    @Test
    void U23_disconnect_closesTheSocketsOfThePrincipal() {
        publisher.disconnect("some-principal");

        verify(sockets).closeAll("some-principal");
    }

    // U28: goes red when the coalesced message is offered at call time.
    @Test
    void U28_coalesced_isOfferedOnlyAfterCommit() {
        RealtimeMessage message = sessionMessage();

        TransactionSynchronizationManager.initSynchronization();
        publisher.publishCoalesced("leaderboard", 300, message);
        verifyNoInteractions(coalescer);
        synchronizations().forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        verifyNoInteractions(coalescer);
        TransactionSynchronizationManager.clearSynchronization();

        TransactionSynchronizationManager.initSynchronization();
        publisher.publishCoalesced("leaderboard", 300, message);
        verifyNoInteractions(coalescer);
        synchronizations().forEach(TransactionSynchronization::afterCommit);

        verify(coalescer, times(1)).offer("leaderboard", 300L, message);
    }

    // U34: goes red when the windowMs check (or the key check) is dropped.
    @Test
    void U34_coalesced_withABadKeyOrWindow_throwsAtCall() {
        RealtimeMessage message = sessionMessage();

        assertThatThrownBy(() -> publisher.publishCoalesced(null, 100, message)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> publisher.publishCoalesced("  ", 100, message)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> publisher.publishCoalesced("k", 0, message)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> publisher.publishCoalesced("k", -5, message)).isInstanceOf(IllegalArgumentException.class);
        verify(coalescer, never()).offer(anyString(), anyLong(), any());
    }
}
