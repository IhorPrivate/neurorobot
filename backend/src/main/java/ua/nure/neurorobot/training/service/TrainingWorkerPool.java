package ua.nure.neurorobot.training.service;

import jakarta.annotation.PreDestroy;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import ua.nure.neurorobot.training.config.TrainingProperties;

/**
 * Bounded pool of platform threads that runs training jobs. One dispatcher thread claims queued jobs through
 * {@link JobStore#claimNext()} while a worker slot is free and hands each to {@link TrainingJobRunner}. Training is
 * CPU-bound, so there are no virtual threads and no request thread ever trains.
 */
@Component
public class TrainingWorkerPool implements JobQueueSignal {

    private static final Logger LOG = LoggerFactory.getLogger(TrainingWorkerPool.class);

    private final JobStore store;
    private final TrainingJobRunner runner;
    private final StopFlags flags;
    private final TrainingProperties properties;
    private final int workers;
    private final ThreadPoolExecutor executor;
    private final Semaphore slots;
    private final Set<UUID> running = ConcurrentHashMap.newKeySet();
    private final Object wakeMonitor = new Object();
    private final AtomicBoolean started = new AtomicBoolean(false);
    private boolean wakePending;
    private volatile boolean stopping;
    private volatile Thread dispatcher;

    /**
     * Creates the pool for this machine's processors.
     *
     * @param store      claims jobs
     * @param runner     runs one job
     * @param flags      stop requests
     * @param properties pool configuration
     */
    @Autowired
    public TrainingWorkerPool(JobStore store, TrainingJobRunner runner, StopFlags flags, TrainingProperties properties) {
        this(store, runner, flags, properties, Runtime.getRuntime().availableProcessors());
    }

    TrainingWorkerPool(JobStore store, TrainingJobRunner runner, StopFlags flags, TrainingProperties properties, int cores) {
        this.store = store;
        this.runner = runner;
        this.flags = flags;
        this.properties = properties;
        this.workers = effectiveWorkers(properties.workers(), cores);
        this.slots = new Semaphore(workers);
        this.executor = new ThreadPoolExecutor(workers, workers, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(workers), Thread.ofPlatform().name("training-worker-", 0).factory(),
                new ThreadPoolExecutor.AbortPolicy());
    }

    /**
     * Number of worker threads to use.
     *
     * @param configured value of {@code neurorobot.training.workers}
     * @param cores      processors of this machine
     * @return {@code max(1, min(configured, cores))}
     */
    static int effectiveWorkers(int configured, int cores) {
        return Math.max(1, Math.min(configured, cores));
    }

    /**
     * Number of worker threads of this pool.
     *
     * @return the effective size
     */
    public int workers() {
        return workers;
    }

    /** Recovers the jobs a stopped instance left behind, then starts the dispatcher. */
    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        if (!started.compareAndSet(false, true)) {
            return;
        }
        try {
            int requeued = store.recoverAtStartup();
            LOG.info("Training recovery requeued {} jobs", requeued);
        } catch (RuntimeException e) {
            LOG.error("Training recovery failed", e);
        }
        Thread thread = Thread.ofPlatform().name("training-dispatch").daemon(true).unstarted(this::dispatchLoop);
        dispatcher = thread;
        thread.start();
        LOG.info("Training pool started with {} workers", workers);
    }

    /** Asks every running job to stop with a checkpoint, then waits up to {@code shutdownWaitMs} for the workers. */
    @PreDestroy
    public void stop() {
        stopping = true;
        Thread thread = dispatcher;
        if (thread != null) {
            thread.interrupt();
            try {
                thread.join(2000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        for (UUID jobId : running) {
            flags.request(jobId, StopReason.SHUTDOWN);
        }
        executor.shutdown();
        try {
            if (!executor.awaitTermination(properties.shutdownWaitMs(), TimeUnit.MILLISECONDS)) {
                LOG.warn("Training workers did not stop in {} ms; start-up recovery will requeue their jobs", properties.shutdownWaitMs());
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            executor.shutdownNow();
        }
    }

    @Override
    public void jobQueued() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    wake();
                }
            });
        } else {
            wake();
        }
    }

    private void wake() {
        synchronized (wakeMonitor) {
            wakePending = true;
            wakeMonitor.notifyAll();
        }
    }

    private void awaitWake() throws InterruptedException {
        synchronized (wakeMonitor) {
            if (!wakePending) {
                wakeMonitor.wait(properties.idlePollMs());
            }
            wakePending = false;
        }
    }

    private void dispatchLoop() {
        while (!stopping) {
            try {
                slots.acquire();
                Optional<ClaimedJob> claimed;
                try {
                    claimed = store.claimNext();
                } catch (RuntimeException e) {
                    LOG.error("Claiming a training job failed", e);
                    claimed = Optional.empty();
                }
                if (claimed.isEmpty()) {
                    slots.release();
                    awaitWake();
                    continue;
                }
                submit(claimed.get());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (RuntimeException e) {
                LOG.error("Training dispatcher step failed", e);
            }
        }
    }

    private void submit(ClaimedJob job) {
        running.add(job.jobId());
        try {
            executor.execute(() -> runOne(job));
        } catch (RejectedExecutionException e) {
            running.remove(job.jobId());
            slots.release();
            LOG.warn("Training job {} was not accepted by the pool; requeueing it", job.jobId());
            try {
                store.settleNonFinal(job.jobId(), StopReason.SHUTDOWN);
            } catch (RuntimeException failure) {
                LOG.error("Training job {} could not be requeued; start-up recovery will do it", job.jobId(), failure);
            }
        }
    }

    private void runOne(ClaimedJob job) {
        try {
            runner.run(job);
        } catch (RuntimeException e) {
            LOG.error("Training job {} ended with an unexpected error", job.jobId(), e);
        } finally {
            running.remove(job.jobId());
            slots.release();
            wake();
        }
    }
}
