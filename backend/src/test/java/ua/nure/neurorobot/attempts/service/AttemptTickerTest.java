package ua.nure.neurorobot.attempts.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.attempts.config.AttemptsProperties;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.attempts.dto.AttemptStatus;
import ua.nure.neurorobot.attempts.model.Attempt;
import ua.nure.neurorobot.attempts.repository.AttemptRepository;
import ua.nure.neurorobot.events.api.SessionPaused;
import ua.nure.neurorobot.events.api.SessionResumed;
import ua.nure.neurorobot.models.service.ModelQuery;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.service.DefaultSessionClock;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionState;
import ua.nure.neurorobot.simulation.ReferenceModels;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.service.WorldConfigService;

/** Rows T26-T30: the pacing of runs on the ticker pool, with a mocked tick and real timers (every wait is bounded). */
class AttemptTickerTest {

    private static final int FAST = 20;
    private static final SessionState ACTIVE = new SessionState(SessionStatus.ACTIVE, 1, false, 5);
    private static final SessionState PAUSED = new SessionState(SessionStatus.ACTIVE, 1, true, 6);

    private final TickProcessor processor = mock(TickProcessor.class);
    private final ModelQuery models = mock(ModelQuery.class);
    private final SessionQuery sessions = mock(SessionQuery.class);
    private final AttemptRepository attempts = mock(AttemptRepository.class);
    private final ParticipantDirectory directory = mock(ParticipantDirectory.class);
    private final WorldConfigService worldConfig = mock(WorldConfigService.class);
    private final ModelSnapshot model = ReferenceModels.ref().snapshot();
    private final Map<UUID, AtomicInteger> ticks = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> seenIntervals = new ConcurrentHashMap<>();

    private AttemptTicker ticker;

    @BeforeEach
    void wire() {
        ticker = new AttemptTicker(processor, models, sessions, new DefaultSessionClock(Clock.fixed(AttemptTestData.NOW,
                ZoneOffset.UTC)), attempts, directory, worldConfig, new AttemptsProperties(2, 3));
        when(models.snapshot(any(), any())).thenReturn(model);
        when(sessions.state(any())).thenReturn(ACTIVE);
        when(worldConfig.getStageDefinition(anyString(), anyString(), anyInt())).thenReturn(level(50));
    }

    @AfterEach
    void stop() {
        ticker.stop();
    }

    private static LevelDefinition level(int intervalMs) {
        LevelDefinition base = AttemptTestData.level(1);
        return new LevelDefinition(1, base.name(), 3, base.tickLimit(), intervalMs, base.baseObservationKeys(), List.of(),
                List.of(), List.of(), List.of(), List.of(), base.challengeSeed());
    }

    private TickTarget target(UUID sessionId) {
        return new TickTarget(UUID.randomUUID(), UUID.randomUUID(), sessionId, model.id(), FAST);
    }

    private int ticksOf(TickTarget t) {
        AtomicInteger count = ticks.get(t.attemptId());
        return count == null ? 0 : count.get();
    }

    /** Counts every tick of the target and answers with the outcome the function gives for the running count. */
    private void answer(java.util.function.IntFunction<TickOutcome> outcome) {
        when(processor.tick(any(TickTarget.class), any(ModelSnapshot.class))).thenAnswer(invocation -> {
            TickTarget t = invocation.getArgument(0);
            seenIntervals.put(t.attemptId(), t.tickIntervalMs());
            int n = ticks.computeIfAbsent(t.attemptId(), id -> new AtomicInteger()).incrementAndGet();
            return outcome.apply(n);
        });
    }

    private static void await(String what, BooleanSupplier condition) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!condition.getAsBoolean()) {
            assertThat(System.nanoTime()).as("waiting for " + what).isLessThan(deadline);
            LockSupport.parkNanos(5_000_000L);
        }
    }

    /** True when nothing happened for the given time. */
    private static boolean quietFor(long millis, BooleanSupplier changed) throws InterruptedException {
        return !new CountDownLatch(1).await(millis, TimeUnit.MILLISECONDS) && !changed.getAsBoolean();
    }

    @Test
    @DisplayName("T26 start twice makes one run; FINISHED and STOPPED cancel the run and remove it")
    void start_twiceMakesOneRun_andEndingOutcomesRemoveIt() throws Exception {
        // red when put replaces compute (the second schedule runs beside the first: two ticks overlap)
        AtomicInteger inside = new AtomicInteger();
        AtomicInteger maxInside = new AtomicInteger();
        AtomicInteger calls = new AtomicInteger();
        when(processor.tick(any(TickTarget.class), any(ModelSnapshot.class))).thenAnswer(invocation -> {
            maxInside.accumulateAndGet(inside.incrementAndGet(), Math::max);
            LockSupport.parkNanos(40_000_000L);
            inside.decrementAndGet();
            calls.incrementAndGet();
            return TickOutcome.CONTINUE;
        });
        TickTarget target = target(UUID.randomUUID());

        ticker.start(target);
        ticker.start(target);

        assertThat(ticker.liveRuns()).isEqualTo(1);
        await("five ticks", () -> calls.get() >= 5);
        assertThat(maxInside.get()).isEqualTo(1);
        assertThat(ticker.liveRuns()).isEqualTo(1);
        ticker.stop();
        await("no tick in flight", () -> inside.get() == 0);

        // ending outcomes
        TickTarget finished = target(UUID.randomUUID());
        TickTarget stopped = target(UUID.randomUUID());
        TickProcessor endingProcessor = mock(TickProcessor.class);
        AttemptTicker second = new AttemptTicker(endingProcessor, models, sessions,
                new DefaultSessionClock(Clock.fixed(AttemptTestData.NOW, ZoneOffset.UTC)), attempts, directory, worldConfig,
                new AttemptsProperties(2, 3));
        try {
            when(endingProcessor.tick(any(TickTarget.class), any(ModelSnapshot.class))).thenAnswer(invocation -> {
                TickTarget t = invocation.getArgument(0);
                ticks.computeIfAbsent(t.attemptId(), id -> new AtomicInteger()).incrementAndGet();
                if (t.attemptId().equals(finished.attemptId())) {
                    return TickOutcome.FINISHED;
                }
                return TickOutcome.STOPPED;
            });
            second.start(finished);
            second.start(stopped);

            await("both runs removed", () -> second.liveRuns() == 0);
            assertThat(ticksOf(finished)).isEqualTo(1);
            assertThat(ticksOf(stopped)).isEqualTo(1);
            assertThat(quietFor(200, () -> ticksOf(finished) + ticksOf(stopped) != 2)).isTrue();
        } finally {
            second.stop();
        }
    }

    @Test
    @DisplayName("T27 pause parks only the runs of that session; resume starts the RUNNING attempts of that session with the level's interval")
    void pauseAndResume_actOnTheirOwnSessionOnly() throws Exception {
        // red when onPaused parks every run (the other session's ticks stop too)
        answer(n -> TickOutcome.CONTINUE);
        UUID paused = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        TickTarget inPaused = target(paused);
        TickTarget inOther = target(other);
        when(sessions.state(paused)).thenReturn(PAUSED); // the pause is in force: the re-check after onPaused restarts nothing
        ticker.start(inPaused);
        ticker.start(inOther);
        await("both run", () -> ticksOf(inPaused) >= 2 && ticksOf(inOther) >= 2);

        ticker.onPaused(new SessionPaused(paused, UUID.randomUUID(), 6L, AttemptTestData.NOW));

        assertThat(ticker.liveRuns()).isEqualTo(1);
        int otherNow = ticksOf(inOther);
        await("the other session goes on", () -> ticksOf(inOther) >= otherNow + 3);
        int pausedAfter = ticksOf(inPaused);
        await("two more ticks of the other session", () -> ticksOf(inOther) >= otherNow + 5);
        assertThat(ticksOf(inPaused)).isEqualTo(pausedAfter);

        // resume: the repository knows the RUNNING attempt of the paused session
        UUID pupil = inPaused.participantId();
        Attempt row = AttemptTestData.attempt(inPaused.attemptId(), pupil, 1, 1);
        row.setModelId(model.id());
        when(sessions.state(paused)).thenReturn(ACTIVE);
        when(directory.idsBySession(paused)).thenReturn(List.of(pupil));
        when(attempts.findByParticipantIdInAndStatus(List.of(pupil), AttemptStatus.RUNNING)).thenReturn(List.of(row));

        ticker.onResumed(new SessionResumed(paused, UUID.randomUUID(), 7L, 1000L, AttemptTestData.NOW));

        await("the resumed run ticks", () -> ticksOf(inPaused) > pausedAfter);
        assertThat(ticker.liveRuns()).isEqualTo(2);
        assertThat(seenIntervals.get(inPaused.attemptId())).isEqualTo(50);
    }

    /**
     * Returns when every task submitted to the pool before the call has finished: as many marker tasks as the pool has
     * core threads wait for each other, so both threads sit in markers and an earlier task (taken first, FIFO) is done.
     */
    private void drainPool() throws InterruptedException {
        java.util.concurrent.ScheduledThreadPoolExecutor pool = (java.util.concurrent.ScheduledThreadPoolExecutor)
                org.springframework.test.util.ReflectionTestUtils.getField(ticker, "pool");
        int threads = pool.getCorePoolSize();
        CountDownLatch together = new CountDownLatch(threads);
        CountDownLatch done = new CountDownLatch(threads);
        for (int i = 0; i < threads; i++) {
            pool.execute(() -> {
                together.countDown();
                try {
                    together.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                done.countDown();
            });
        }
        assertThat(done.await(10, TimeUnit.SECONDS)).as("the pool drained").isTrue();
    }

    @Test
    @DisplayName("U1 an optimistic-lock failure is a failed tick: the run stays live and ticks again; a CONTINUE resets the count; three in a row park it with one ERROR")
    void tick_whenOptimisticLockFails_isRetriedAndParkedAfterThreeInARow() throws Exception {
        // red when the optimistic catch parks the run at once (it would be removed after one tick, not after the sixth call)
        ch.qos.logback.classic.Logger logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory
                .getLogger(AttemptTicker.class);
        ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent> appender =
                new ch.qos.logback.core.read.ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            AtomicInteger calls = new AtomicInteger();
            AtomicInteger liveAtSecondCall = new AtomicInteger(-1);
            // locked, locked, ok, locked, locked, locked: six calls in all, then parked
            TickTarget target = target(UUID.randomUUID());
            when(processor.tick(any(TickTarget.class), any(ModelSnapshot.class))).thenAnswer(invocation -> {
                int n = calls.incrementAndGet();
                if (n == 2) {
                    liveAtSecondCall.set(ticker.liveRuns()); // read inside the tick, so a slow test thread cannot see a later state
                }
                if (n == 3) {
                    return TickOutcome.CONTINUE;
                }
                throw new ObjectOptimisticLockingFailureException(Attempt.class, target.attemptId());
            });

            ticker.start(target);

            await("run parked", () -> ticker.liveRuns() == 0);
            assertThat(liveAtSecondCall.get()).as("the run was live after the first failure").isEqualTo(1);
            assertThat(calls.get()).isEqualTo(6);
            assertThat(quietFor(200, () -> calls.get() != 6)).isTrue();
            long errors = appender.list.stream().filter(e -> e.getLevel() == ch.qos.logback.classic.Level.ERROR).count();
            assertThat(errors).isEqualTo(1L);
        } finally {
            logger.detachAppender(appender);
        }
    }

    @Test
    @DisplayName("U2 after onPaused a session that can advance restarts its parked runs on the pool; a session still paused restarts nothing")
    void onPaused_restartsTheParkedRuns_onlyWhenTheSessionCanAdvance() throws Exception {
        // red when the pool.execute(restartAllIfAdvancing) block is deleted from onPaused (liveRuns stays at 1)
        answer(n -> TickOutcome.CONTINUE);
        UUID advancing = UUID.randomUUID();
        UUID frozen = UUID.randomUUID();
        TickTarget a = target(advancing);
        TickTarget b = target(advancing);
        TickTarget c = target(frozen);
        when(sessions.state(advancing)).thenReturn(ACTIVE);
        when(sessions.state(frozen)).thenReturn(PAUSED);
        ticker.start(a);
        ticker.start(b);
        ticker.start(c);
        await("all run", () -> ticksOf(a) >= 2 && ticksOf(b) >= 2 && ticksOf(c) >= 2);

        // a resume has committed before the listener of the pause ran: the session can advance
        ticker.onPaused(new SessionPaused(advancing, UUID.randomUUID(), 6L, AttemptTestData.NOW));

        await("the parked runs are started again", () -> ticker.liveRuns() == 3);
        int aNow = ticksOf(a);
        int bNow = ticksOf(b);
        await("they tick again", () -> ticksOf(a) >= aNow + 2 && ticksOf(b) >= bNow + 2);

        // the session is still paused: its run stays parked
        ticker.onPaused(new SessionPaused(frozen, UUID.randomUUID(), 7L, AttemptTestData.NOW));

        await("the other runs go on", () -> ticksOf(a) >= aNow + 6);
        int cAfter = ticksOf(c);
        assertThat(quietFor(200, () -> ticksOf(c) != cAfter)).isTrue();
        assertThat(ticker.liveRuns()).isEqualTo(2);
    }

    @Test
    @DisplayName("U3 onPaused without a live run reads no state; a failing re-check is contained and leaves the pool usable; after the pool is shut down onPaused is ignored")
    void onPaused_withoutRuns_failingRecheck_andShutPool_areContained() throws Exception {
        // red when the parked.isEmpty() return is dropped (state is read) or the try/catch of the re-check is dropped (the exception escapes)
        UUID empty = UUID.randomUUID();
        ticker.onPaused(new SessionPaused(empty, UUID.randomUUID(), 6L, AttemptTestData.NOW));
        drainPool(); // a re-check submitted by onPaused has run once this returns
        org.mockito.Mockito.verify(sessions, org.mockito.Mockito.never()).state(empty);
        assertThat(ticker.liveRuns()).isZero();

        // a re-check whose state read throws: logged, nothing escapes, the pool still works
        answer(n -> TickOutcome.CONTINUE);
        UUID broken = UUID.randomUUID();
        CountDownLatch recheck = new CountDownLatch(1);
        when(sessions.state(broken)).thenAnswer(invocation -> {
            recheck.countDown();
            throw new IllegalStateException("session gone");
        });
        TickTarget inBroken = target(broken);
        ticker.start(inBroken);
        await("the run ticks", () -> ticksOf(inBroken) >= 1);
        ticker.onPaused(new SessionPaused(broken, UUID.randomUUID(), 6L, AttemptTestData.NOW));
        assertThat(recheck.await(10, TimeUnit.SECONDS)).as("the re-check ran").isTrue();
        assertThat(ticker.liveRuns()).isZero();
        TickTarget later = target(UUID.randomUUID());
        ticker.start(later);
        await("a later run still ticks", () -> ticksOf(later) >= 2);

        // the pool is shut down while a run is still registered: onPaused parks it and ignores the rejected re-check
        UUID shut = UUID.randomUUID();
        ticker.start(target(shut));
        assertThat(ticker.liveRuns()).isEqualTo(2);
        ((java.util.concurrent.ScheduledThreadPoolExecutor) org.springframework.test.util.ReflectionTestUtils
                .getField(ticker, "pool")).shutdownNow();
        ticker.onPaused(new SessionPaused(shut, UUID.randomUUID(), 7L, AttemptTestData.NOW));
        assertThat(ticker.liveRuns()).isEqualTo(1);
    }

    @Test
    @DisplayName("U4 resumeSession starts the other attempts when the stage of one cannot be read: three RUNNING attempts, the second throws, two runs live")
    void resumeSession_whenOneAttemptFails_startsTheOthers() throws Exception {
        // red when the per-attempt try/catch is removed (the exception leaves the method and only the first is started)
        answer(n -> TickOutcome.CONTINUE);
        UUID session = UUID.randomUUID();
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        UUID p3 = UUID.randomUUID();
        Attempt first = AttemptTestData.attempt(UUID.randomUUID(), p1, 1, 1);
        Attempt second = AttemptTestData.attempt(UUID.randomUUID(), p2, 2, 1);
        Attempt third = AttemptTestData.attempt(UUID.randomUUID(), p3, 1, 1);
        first.setModelId(model.id());
        second.setModelId(model.id());
        third.setModelId(model.id());
        when(sessions.state(session)).thenReturn(ACTIVE);
        when(directory.idsBySession(session)).thenReturn(List.of(p1, p2, p3));
        when(attempts.findByParticipantIdInAndStatus(List.of(p1, p2, p3), AttemptStatus.RUNNING))
                .thenReturn(List.of(first, second, third));
        when(worldConfig.getStageDefinition(AttemptTestData.WORLD_KEY, AttemptTestData.WORLD_VERSION, 2))
                .thenThrow(new IllegalStateException("no such stage"));

        ticker.resumeSession(session);

        assertThat(ticker.liveRuns()).isEqualTo(2);
        await("the first and the third tick", () -> ticks.containsKey(first.getId()) && ticks.containsKey(third.getId()));
        assertThat(ticks).doesNotContainKey(second.getId());
    }

    @Test
    @DisplayName("T28 a frozen tick whose session has meanwhile resumed starts the run again; a session still paused stays parked")
    void frozenTick_restartsOnlyWhenTheSessionCanAdvance() throws Exception {
        // red when there is no re-check after the park (the run of the resumed session stays parked)
        answer(n -> n == 1 ? TickOutcome.FROZEN : TickOutcome.CONTINUE);
        TickTarget resumed = target(UUID.randomUUID());
        TickTarget stillPaused = target(UUID.randomUUID());
        when(sessions.state(resumed.sessionId())).thenReturn(ACTIVE);
        when(sessions.state(stillPaused.sessionId())).thenReturn(PAUSED);

        ticker.start(stillPaused);
        await("the paused session's frozen tick", () -> ticksOf(stillPaused) == 1);
        await("parked", () -> ticker.liveRuns() == 0);
        assertThat(quietFor(200, () -> ticksOf(stillPaused) != 1)).isTrue();

        ticker.start(resumed);
        await("the resumed session ticks again", () -> ticksOf(resumed) >= 3);
        assertThat(ticker.liveRuns()).isEqualTo(1);
    }

    @Test
    @DisplayName("T29 resumeRunning starts the RUNNING attempts of sessions that can advance and leaves paused ones parked")
    void resumeRunning_startsOnlyAttemptsOfAdvancingSessions() throws Exception {
        // red when canAdvance is ignored (the paused session's attempt would tick)
        answer(n -> TickOutcome.CONTINUE);
        UUID active = UUID.randomUUID();
        UUID paused = UUID.randomUUID();
        Attempt inActive = AttemptTestData.attempt(UUID.randomUUID(), UUID.randomUUID(), 1, 1);
        Attempt inPaused = AttemptTestData.attempt(UUID.randomUUID(), UUID.randomUUID(), 1, 1);
        Attempt broken = AttemptTestData.attempt(UUID.randomUUID(), UUID.randomUUID(), 1, 1);
        inActive.setModelId(model.id());
        inActive.setSteps(3); // a restart continues a run that already has steps
        inPaused.setModelId(model.id());
        when(attempts.findByStatusOrderByStartedAtAsc(AttemptStatus.RUNNING)).thenReturn(List.of(broken, inPaused, inActive));
        when(directory.sessionIdOf(broken.getParticipantId())).thenThrow(new IllegalStateException("participant gone"));
        when(directory.sessionIdOf(inPaused.getParticipantId())).thenReturn(paused);
        when(directory.sessionIdOf(inActive.getParticipantId())).thenReturn(active);
        when(sessions.state(active)).thenReturn(ACTIVE);
        when(sessions.state(paused)).thenReturn(PAUSED);

        ticker.resumeRunning();

        assertThat(ticker.liveRuns()).isEqualTo(1);
        await("the active attempt ticks", () -> ticks.containsKey(inActive.getId()) && ticks.get(inActive.getId()).get() >= 2);
        assertThat(ticks).doesNotContainKey(inPaused.getId());
        assertThat(ticks).doesNotContainKey(broken.getId());
        assertThat(seenIntervals.get(inActive.getId())).isEqualTo(50);
    }

    @Test
    @DisplayName("T30 a failing tick is retried; after three failures in a row the run is parked; a good tick resets the count; nothing escapes the task")
    void failingTicks_areRetriedAndThenParked() throws Exception {
        // red when the exception is rethrown from the task (a fixed-rate task would silently stop after the first failure)
        AtomicInteger calls = new AtomicInteger();
        // fail, fail, ok, fail, fail, fail: six calls in all, then parked
        when(processor.tick(any(TickTarget.class), any(ModelSnapshot.class))).thenAnswer(invocation -> {
            int n = calls.incrementAndGet();
            if (n == 3) {
                return TickOutcome.CONTINUE;
            }
            throw new IllegalStateException("tick " + n + " fails");
        });
        TickTarget target = target(UUID.randomUUID());

        ticker.start(target);

        await("run parked", () -> ticker.liveRuns() == 0);
        assertThat(calls.get()).isEqualTo(6);
        assertThat(quietFor(200, () -> calls.get() != 6)).isTrue();
    }

    @Test
    @DisplayName("T63 a model that cannot be loaded counts as a failed tick; the run is parked after three and its row stays untouched")
    void failingModelLoad_isCountedLikeAFailedTick() throws Exception {
        // red when the snapshot lookup sits outside the failure handling (the exception would end the task)
        AtomicInteger loads = new AtomicInteger();
        when(models.snapshot(any(), any())).thenAnswer(invocation -> {
            loads.incrementAndGet();
            throw new IllegalStateException("model gone");
        });
        TickTarget target = target(UUID.randomUUID());

        ticker.start(target);

        await("run parked", () -> ticker.liveRuns() == 0);
        assertThat(loads.get()).isEqualTo(3);
        org.mockito.Mockito.verifyNoInteractions(processor);
    }

    @Test
    @DisplayName("T67 resuming a session that is still paused or has no participants starts nothing; a resume that fails does not stop the pool")
    void resume_ofPausedOrEmptySession_startsNothing_andAFailingResumeIsContained() throws Exception {
        // red when resumeSession skips canAdvance (a paused session would be started) or lets the failure kill the pool thread
        answer(n -> TickOutcome.CONTINUE);
        UUID paused = UUID.randomUUID();
        UUID empty = UUID.randomUUID();
        when(sessions.state(paused)).thenReturn(PAUSED);
        when(sessions.state(empty)).thenReturn(ACTIVE);
        when(directory.idsBySession(empty)).thenReturn(List.of());

        ticker.resumeSession(paused);
        ticker.resumeSession(empty);

        assertThat(ticker.liveRuns()).isZero();
        org.mockito.Mockito.verify(directory, org.mockito.Mockito.never()).idsBySession(paused);
        org.mockito.Mockito.verifyNoInteractions(attempts);

        UUID broken = UUID.randomUUID();
        when(sessions.state(broken)).thenThrow(new IllegalStateException("session gone"));
        ticker.onResumed(new SessionResumed(broken, UUID.randomUUID(), 7L, 10L, AttemptTestData.NOW));

        UUID good = UUID.randomUUID();
        UUID pupil = UUID.randomUUID();
        Attempt row = AttemptTestData.attempt(UUID.randomUUID(), pupil, 1, 1);
        row.setModelId(model.id());
        when(directory.idsBySession(good)).thenReturn(List.of(pupil));
        when(attempts.findByParticipantIdInAndStatus(List.of(pupil), AttemptStatus.RUNNING)).thenReturn(List.of(row));
        ticker.onResumed(new SessionResumed(good, UUID.randomUUID(), 8L, 10L, AttemptTestData.NOW));

        await("the later resume still runs", () -> ticksOf(new TickTarget(row.getId(), pupil, good, model.id(), FAST)) >= 2);
        assertThat(ticker.liveRuns()).isEqualTo(1);
    }

    @Test
    @DisplayName("T68 a tick that fails with SESSION_NOT_FOUND or PARTICIPANT_NOT_FOUND parks the run at once: no retry, no failure count")
    void tick_whenSessionOrParticipantIsGone_parksTheRunQuietly() throws Exception {
        // red when the exception is counted as a failed tick (the run would be retried and ticked three times)
        for (ProblemCode code : new ProblemCode[] {ProblemCode.SESSION_NOT_FOUND, ProblemCode.PARTICIPANT_NOT_FOUND}) {
            TickTarget gone = target(UUID.randomUUID());
            org.mockito.Mockito.doAnswer(invocation -> {
                TickTarget t = invocation.getArgument(0);
                ticks.computeIfAbsent(t.attemptId(), id -> new AtomicInteger()).incrementAndGet();
                throw new ApiException(code, "gone");
            }).when(processor).tick(any(TickTarget.class), any(ModelSnapshot.class));

            ticker.start(gone);

            await(code + " parks the run", () -> ticker.liveRuns() == 0 && ticksOf(gone) >= 1);
            assertThat(quietFor(250, () -> ticksOf(gone) != 1)).as(code + " is not retried").isTrue();
            assertThat(ticksOf(gone)).isEqualTo(1);
        }
    }

    @Test
    @DisplayName("T70 an ApiException with any other code is a failed tick: retried, parked after three in a row")
    void tick_whenAnotherApiExceptionIsThrown_countsAsAFailedTick() throws Exception {
        // red when every ApiException parks the run at once (it would tick once, not three times)
        TickTarget failing = target(UUID.randomUUID());
        org.mockito.Mockito.doAnswer(invocation -> {
            TickTarget t = invocation.getArgument(0);
            ticks.computeIfAbsent(t.attemptId(), id -> new AtomicInteger()).incrementAndGet();
            throw new ApiException(ProblemCode.SESSION_FINISHED, "over");
        }).when(processor).tick(any(TickTarget.class), any(ModelSnapshot.class));

        ticker.start(failing);

        await("three failed ticks", () -> ticksOf(failing) >= 3 && ticker.liveRuns() == 0);
        assertThat(quietFor(250, () -> ticksOf(failing) != 3)).as("parked after the third").isTrue();
        assertThat(ticksOf(failing)).isEqualTo(3);
    }

    @Test
    @DisplayName("T64 onReady resumes like resumeRunning; a start after stop schedules nothing and a resume after stop is ignored")
    void onReadyAndStop_behaveAsDocumented() throws Exception {
        // red when onReady does not call resumeRunning
        answer(n -> TickOutcome.CONTINUE);
        UUID active = UUID.randomUUID();
        Attempt row = AttemptTestData.attempt(UUID.randomUUID(), UUID.randomUUID(), 1, 1);
        row.setModelId(model.id());
        when(attempts.findByStatusOrderByStartedAtAsc(AttemptStatus.RUNNING)).thenReturn(List.of(row));
        when(directory.sessionIdOf(row.getParticipantId())).thenReturn(active);

        ticker.onReady();

        assertThat(ticker.liveRuns()).isEqualTo(1);
        ticker.stop();
        assertThat(ticker.liveRuns()).isZero();
        ticker.start(target(active));
        assertThat(ticker.liveRuns()).isZero();
        ticker.onResumed(new SessionResumed(active, UUID.randomUUID(), 7L, 10L, AttemptTestData.NOW));
        assertThat(ticker.liveRuns()).isZero();
    }
}
