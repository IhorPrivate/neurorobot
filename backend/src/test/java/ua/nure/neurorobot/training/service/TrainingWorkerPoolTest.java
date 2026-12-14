package ua.nure.neurorobot.training.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import ua.nure.neurorobot.training.config.TrainingProperties;

/** Rows U26 to U28: the bounded pool of platform worker threads. */
class TrainingWorkerPoolTest {

    private final JobStore store = mock(JobStore.class);
    private final TrainingJobRunner runner = mock(TrainingJobRunner.class);
    private final StopFlags flags = new StopFlags();
    private TrainingWorkerPool pool;

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
        if (pool != null) {
            pool.stop();
        }
    }

    private static ClaimedJob job() {
        return new ClaimedJob(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), true);
    }

    private TrainingWorkerPool pool(int workers, long idlePollMs, long shutdownWaitMs, int cores) {
        pool = new TrainingWorkerPool(store, runner, flags, new TrainingProperties(workers, idlePollMs, 0L, shutdownWaitMs), cores);
        return pool;
    }

    @Test
    @DisplayName("U26 at most n jobs run at once (5 claimed, runner blocked) and the workers are platform threads named training-worker-")
    void U26_boundedPlatformPool() {
        // red when the executor is virtual-thread based or has n + 1 slots
        List<ClaimedJob> five = List.of(job(), job(), job(), job(), job());
        when(store.claimNext()).thenReturn(Optional.of(five.get(0)), Optional.of(five.get(1)), Optional.of(five.get(2)),
                Optional.of(five.get(3)), Optional.of(five.get(4)), Optional.empty());
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger current = new AtomicInteger();
        AtomicInteger max = new AtomicInteger();
        AtomicInteger finished = new AtomicInteger();
        List<Thread> threads = new CopyOnWriteArrayList<>();
        doAnswer(inv -> {
            threads.add(Thread.currentThread());
            max.accumulateAndGet(current.incrementAndGet(), Math::max);
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            current.decrementAndGet();
            finished.incrementAndGet();
            return null;
        }).when(runner).run(any(ClaimedJob.class));

        pool(2, 20L, 2000L, 8).start();

        assertThat(Await.until(() -> current.get() == 2)).isTrue();
        // the third job is not even claimed while both slots are taken
        verify(store, after(200).times(2)).claimNext();
        assertThat(current.get()).isEqualTo(2);
        release.countDown();
        assertThat(Await.until(() -> finished.get() == 5)).isTrue();

        assertThat(max.get()).isEqualTo(2);
        assertThat(threads).allSatisfy(t -> {
            assertThat(t.isVirtual()).isFalse();
            assertThat(t.getName()).startsWith("training-worker-");
        });
        assertThat(pool.workers()).isEqualTo(2);
    }

    @Test
    @DisplayName("U27 effective workers = max(1, min(workers, cores)); a wake inside a transaction comes only after commit, never after rollback")
    void U27_sizingAndWake() {
        // red when the wake is immediate: the second claim would happen before the commit
        assertThat(TrainingWorkerPool.effectiveWorkers(2, 8)).isEqualTo(2);
        assertThat(TrainingWorkerPool.effectiveWorkers(4, 2)).isEqualTo(2);
        assertThat(TrainingWorkerPool.effectiveWorkers(1, 1)).isEqualTo(1);
        assertThat(TrainingWorkerPool.effectiveWorkers(3, 0)).isEqualTo(1);

        when(store.claimNext()).thenReturn(Optional.empty());
        pool(2, 60_000L, 1000L, 4).start();
        verify(store, timeout(5000).times(1)).claimNext();

        // inside a transaction that rolls back: no wake
        TransactionSynchronizationManager.initSynchronization();
        pool.jobQueued();
        List<TransactionSynchronization> rolledBack = List.copyOf(TransactionSynchronizationManager.getSynchronizations());
        TransactionSynchronizationManager.clearSynchronization();
        assertThat(rolledBack).hasSize(1);
        verify(store, after(300).times(1)).claimNext();
        rolledBack.forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        verify(store, after(300).times(1)).claimNext();

        // inside a transaction that commits: the wake follows the commit
        TransactionSynchronizationManager.initSynchronization();
        pool.jobQueued();
        List<TransactionSynchronization> committed = List.copyOf(TransactionSynchronizationManager.getSynchronizations());
        TransactionSynchronizationManager.clearSynchronization();
        verify(store, after(300).times(1)).claimNext();
        committed.forEach(TransactionSynchronization::afterCommit);
        verify(store, timeout(5000).times(2)).claimNext();

        // outside a transaction: at once
        pool.jobQueued();
        verify(store, timeout(5000).times(3)).claimNext();
    }

    @Test
    @DisplayName("U28 stop raises SHUTDOWN for every running job and waits shutdownWaitMs for the executor")
    void U28_stop() {
        // red when no SHUTDOWN flag is requested: the runners never see it
        ClaimedJob a = job();
        ClaimedJob b = job();
        when(store.claimNext()).thenReturn(Optional.of(a), Optional.of(b), Optional.empty());
        AtomicInteger started = new AtomicInteger();
        Map<UUID, Boolean> sawShutdown = new ConcurrentHashMap<>();
        doAnswer(inv -> {
            ClaimedJob claimed = inv.getArgument(0);
            started.incrementAndGet();
            sawShutdown.put(claimed.jobId(), Await.until(() -> flags.peek(claimed.jobId()) == StopReason.SHUTDOWN));
            return null;
        }).when(runner).run(any(ClaimedJob.class));
        pool(2, 20L, 30_000L, 4).start();
        assertThat(Await.until(() -> started.get() == 2)).isTrue();

        pool.stop();

        assertThat(sawShutdown).containsEntry(a.jobId(), true).containsEntry(b.jobId(), true);

        // a runner that never ends: stop waits the configured time, then interrupts
        TrainingWorkerPool stuckPool = new TrainingWorkerPool(store, runner, flags, new TrainingProperties(1, 20L, 0L, 300L), 4);
        ClaimedJob stuck = job();
        doReturn(Optional.of(stuck), Optional.empty()).when(store).claimNext();
        CountDownLatch never = new CountDownLatch(1);
        AtomicInteger entered = new AtomicInteger();
        doAnswer(inv -> {
            entered.incrementAndGet();
            try {
                never.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return null;
        }).when(runner).run(any(ClaimedJob.class));
        stuckPool.start();
        assertThat(Await.until(() -> entered.get() == 1)).isTrue();

        long begin = System.nanoTime();
        stuckPool.stop();
        long waitedMs = (System.nanoTime() - begin) / 1_000_000L;

        assertThat(waitedMs).isGreaterThanOrEqualTo(250L);
        assertThat(flags.peek(stuck.jobId())).isEqualTo(StopReason.SHUTDOWN);
    }
}
