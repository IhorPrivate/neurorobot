package ua.nure.neurorobot.training.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import ua.nure.neurorobot.training.config.TrainingProperties;

/** Row U33: the fault paths of the worker pool. */
class TrainingWorkerPoolFaultsTest {

    private final JobStore store = mock(JobStore.class);
    private final TrainingJobRunner runner = mock(TrainingJobRunner.class);
    private final StopFlags flags = new StopFlags();
    private TrainingWorkerPool pool;

    @AfterEach
    void tearDown() {
        Thread.interrupted();
        if (pool != null) {
            pool.stop();
        }
    }

    private static ClaimedJob job() {
        return new ClaimedJob(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), true);
    }

    private TrainingWorkerPool pool(int workers) {
        pool = new TrainingWorkerPool(store, runner, flags, new TrainingProperties(workers, 20L, 0L, 500L), 4);
        return pool;
    }

    @Test
    @DisplayName("U33 a failing recovery does not stop the start, start twice recovers once, and a failing claim is retried")
    void U33_recoveryAndClaimFailures() {
        // red when the recovery failure escapes start(): no dispatcher runs and no job is ever claimed
        when(store.recoverAtStartup()).thenThrow(new IllegalStateException("database down"));
        ClaimedJob later = job();
        when(store.claimNext()).thenThrow(new IllegalStateException("claim failed"))
                .thenReturn(Optional.of(later), Optional.empty());

        pool(1).start();
        pool.start();

        verify(store, timeout(5000).atLeastOnce()).claimNext();
        verify(runner, timeout(5000)).run(later);
        verify(store, times(1)).recoverAtStartup();
    }

    @Test
    @DisplayName("U33 a runner that throws frees its slot: the next job still runs on the single worker")
    void U33_runnerFailureFreesTheSlot() {
        // red when the slot is released only after a clean run: the second job would never start
        ClaimedJob first = job();
        ClaimedJob second = job();
        when(store.claimNext()).thenReturn(Optional.of(first), Optional.of(second), Optional.empty());
        doThrow(new IllegalStateException("boom")).when(runner).run(first);
        AtomicInteger secondRuns = new AtomicInteger();
        doAnswer(inv -> {
            secondRuns.incrementAndGet();
            return null;
        }).when(runner).run(second);

        pool(1).start();

        verify(runner, timeout(5000)).run(second);
        assertThat(secondRuns.get()).isEqualTo(1);
    }

    @Test
    @DisplayName("U33 a stopped executor rejects a claimed job: it goes back through settleNonFinal(SHUTDOWN), also when that fails")
    void U33_rejectedJobIsRequeued() {
        // red when the rejection is not handled: the job stays RUNNING in the database until the next restart
        pool(1).stop();
        ClaimedJob rejected = job();

        ReflectionTestUtils.invokeMethod(pool, "submit", rejected);

        verify(store).settleNonFinal(rejected.jobId(), StopReason.SHUTDOWN);

        ClaimedJob again = job();
        when(store.settleNonFinal(again.jobId(), StopReason.SHUTDOWN)).thenThrow(new IllegalStateException("database down"));
        assertThatCode(() -> ReflectionTestUtils.invokeMethod(pool, "submit", again)).doesNotThrowAnyException();
        verify(store).settleNonFinal(again.jobId(), StopReason.SHUTDOWN);
    }

    @Test
    @DisplayName("U33 stop on an interrupted thread still ends: the interrupt flag is kept and the executor is shut down")
    void U33_stopWhileInterrupted() {
        // red when the InterruptedException of join or awaitTermination escapes or the flag is swallowed
        when(store.claimNext()).thenReturn(Optional.empty());
        pool(1).start();
        verify(store, timeout(5000).atLeastOnce()).claimNext();

        Thread.currentThread().interrupt();
        assertThatCode(pool::stop).doesNotThrowAnyException();

        assertThat(Thread.interrupted()).isTrue();
        verify(store, after(200).times(1)).recoverAtStartup();
    }
}
