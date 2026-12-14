package ua.nure.neurorobot.training;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;

import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import org.mockito.Mockito;
import ua.nure.neurorobot.ai.DqnTrainer;
import ua.nure.neurorobot.ai.EpisodeSummary;
import ua.nure.neurorobot.ai.LearningAlgorithm;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.ai.TrainingCheckpoint;
import ua.nure.neurorobot.ai.TrainingConfig;
import ua.nure.neurorobot.ai.TrainingListener;
import ua.nure.neurorobot.worlds.sdk.StrategyProfile;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;

/**
 * Drives the {@code @MockitoSpyBean LearningAlgorithm} of an integration test. Every mode calls the real trainer with a
 * wrapped listener or stop supplier, so the training itself stays real: it can block a run at an episode until the test
 * lets it go, end a run early without a stop flag (the time limit), or fail with an exception.
 */
final class TrainingGate {

    private static final long HOLD_SECONDS = 60;

    private final LearningAlgorithm spy;
    private final java.util.List<Hold> holds = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final AtomicInteger finishedCalls = new AtomicInteger();

    TrainingGate(LearningAlgorithm spy) {
        this.spy = spy;
    }

    /** A run blocked at one episode until the test lets it go. */
    static final class Hold {
        private final int episode;
        private final boolean onlyFirst;
        private final boolean before;
        private final AtomicInteger arrivals = new AtomicInteger();
        private final Semaphore permits = new Semaphore(0);

        private Hold(int episode, boolean onlyFirst, boolean before) {
            this.episode = episode;
            this.onlyFirst = onlyFirst;
            this.before = before;
        }

        /** Number of runs that reached the episode. */
        int arrivals() {
            return arrivals.get();
        }

        /** Lets one blocked (or the next arriving) run go on. */
        void letOne() {
            permits.release(1);
        }

        /** Lets every blocked and every later run go on. */
        void letAll() {
            permits.release(10_000);
        }

        private void arrive() {
            int number = arrivals.incrementAndGet();
            if (onlyFirst && number > 1) {
                return;
            }
            try {
                permits.tryAcquire(HOLD_SECONDS, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /** Blocks the first run that reaches {@code episode} (absolute episode number) until released. */
    Hold holdAt(int episode) {
        Hold hold = new Hold(episode, true, false);
        holds.add(hold);
        install(hold, 0, null);
        return hold;
    }

    /** Blocks the first run that reaches {@code episode} before the real listener sees the episode, until released. */
    Hold holdBefore(int episode) {
        Hold hold = new Hold(episode, true, true);
        holds.add(hold);
        install(hold, 0, null);
        return hold;
    }

    /** Blocks every run that reaches {@code episode}, each until {@link Hold#letOne} or {@link Hold#letAll}. */
    Hold holdEveryRunAt(int episode) {
        Hold hold = new Hold(episode, false, false);
        holds.add(hold);
        install(hold, 0, null);
        return hold;
    }

    /** Makes every run stop after {@code episodes} episodes of the call, with no stop flag: the time limit of the job. */
    void endEarlyAfter(int episodes) {
        install(null, episodes, null);
    }

    /** Makes every run fail with the exception. */
    void failWith(RuntimeException failure) {
        install(null, 0, failure);
    }

    /** Back to the real algorithm; every hold is opened first, so that no worker stays blocked. */
    void reset() {
        holds.forEach(Hold::letAll);
        holds.clear();
        Mockito.reset(spy);
    }

    /** Number of calls of {@code train} that have returned or thrown since the gate was created. */
    int finishedCalls() {
        return finishedCalls.get();
    }

    private void install(Hold hold, int endAfter, RuntimeException failure) {
        doAnswer(invocation -> {
            if (failure != null) {
                finishedCalls.incrementAndGet();
                throw failure;
            }
            Object[] a = invocation.getArguments();
            TrainingListener listener = (TrainingListener) a[7];
            BooleanSupplier stop = (BooleanSupplier) a[8];
            AtomicInteger inThisCall = new AtomicInteger();
            TrainingListener wrapped = new TrainingListener() {
                @Override
                public void onEpisode(EpisodeSummary summary) {
                    if (hold != null && hold.before && summary.episodeNo() == hold.episode) {
                        hold.arrive();
                    }
                    listener.onEpisode(summary);
                    inThisCall.incrementAndGet();
                    if (hold != null && !hold.before && summary.episodeNo() == hold.episode) {
                        hold.arrive();
                    }
                }

                @Override
                public void onCheckpoint(TrainingCheckpoint checkpoint) {
                    listener.onCheckpoint(checkpoint);
                }
            };
            BooleanSupplier wrappedStop = () -> stop.getAsBoolean() || (endAfter > 0 && inThisCall.get() >= endAfter);
            try {
                return new DqnTrainer().train((WorldAdapter) a[0], (Integer) a[1], (ModelSnapshot) a[2], (StrategyProfile) a[3],
                        (TrainingConfig) a[4], (Long) a[5], (TrainingCheckpoint) a[6], wrapped, wrappedStop);
            } finally {
                finishedCalls.incrementAndGet();
            }
        }).when(spy).train(any(), anyInt(), any(), any(), any(), anyLong(), any(), any(), any());
    }
}
