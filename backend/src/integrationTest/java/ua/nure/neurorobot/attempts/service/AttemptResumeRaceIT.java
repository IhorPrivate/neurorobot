package ua.nure.neurorobot.attempts.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.attempts.AttemptItSupport;
import ua.nure.neurorobot.attempts.dto.AttemptStepDto;
import ua.nure.neurorobot.attempts.model.Attempt;
import ua.nure.neurorobot.events.api.SessionPaused;
import ua.nure.neurorobot.simulation.ReferenceModels;

/**
 * Rows I1-I3 of followups-last-sweep: pause and resume against a tick in flight and against a pause listener that runs
 * late, through the real REST routes. The class is in the package of the ticker because the announcer, the tick target and
 * the pause listener are package-private. It has spy beans, so it has its own application context.
 */
class AttemptResumeRaceIT extends AttemptItSupport {

    private static final int PUPILS = 10;

    @MockitoSpyBean
    private TickProcessor tickProcessor;

    @MockitoSpyBean
    private AttemptAnnouncer announcer;

    @MockitoSpyBean
    private AttemptTicker tickerSpy;

    private static void release(CountDownLatch... latches) {
        for (CountDownLatch latch : latches) {
            latch.countDown();
        }
    }

    private static void waitFor(CountDownLatch latch, String what) throws InterruptedException {
        assertThat(latch.await(WAIT, TimeUnit.SECONDS)).as(what).isTrue();
    }

    private List<Player> joinPupils(Lesson lesson) throws Exception {
        List<Player> pupils = new ArrayList<>();
        for (int i = 0; i < PUPILS; i++) {
            pupils.add(join(lesson, "Pupil" + i, ReferenceModels.ref()));
        }
        return pupils;
    }

    private List<UUID> startAll(List<Player> pupils) throws Exception {
        List<UUID> ids = new ArrayList<>();
        for (Player pupil : pupils) {
            ids.add(startAttempt(pupil));
        }
        return ids;
    }

    private boolean someBackendWaitsForALock() {
        Integer waiting = jdbc.queryForObject(
                "SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock' AND datname = current_database()",
                Integer.class);
        return waiting > 0;
    }

    @Test
    @DisplayName("I1 a tick in flight across pause and resume: no run lost, no step doubled; the attempt ends SUCCESS equal to the plain run")
    void tickInFlight_acrossPauseAndResume_losesNoRunAndDoublesNoStep() throws Exception {
        // red when runTick parks the run on DataIntegrityViolationException (R' is parked after the duplicate key, the row stays RUNNING)
        Lesson lesson = newLesson();
        Player pupil = join(lesson, "Pupil1", ReferenceModels.ref());
        startSession(lesson);
        unlockStageTwo(lesson);
        CountDownLatch atA = new CountDownLatch(1);
        CountDownLatch releaseA = new CountDownLatch(1);
        CountDownLatch atB = new CountDownLatch(1);
        CountDownLatch releaseB = new CountDownLatch(1);
        AtomicBoolean armedA = new AtomicBoolean(true);
        AtomicBoolean armedB = new AtomicBoolean(false);
        AtomicReference<Thread> runR = new AtomicReference<>();
        List<Throwable> tickFailures = new CopyOnWriteArrayList<>();
        try {
            doAnswer(invocation -> {
                if (armedA.compareAndSet(true, false)) {
                    runR.set(Thread.currentThread());
                    atA.countDown();
                    waitFor(releaseA, "release of the tick at A");
                }
                try {
                    return invocation.callRealMethod();
                } catch (Throwable failure) {
                    tickFailures.add(failure);
                    throw failure;
                }
            }).when(tickProcessor).tick(any(TickTarget.class), any(ModelSnapshot.class));
            doAnswer(invocation -> {
                if (Thread.currentThread() == runR.get() && armedB.compareAndSet(true, false)) {
                    atB.countDown();
                    waitFor(releaseB, "release of the step at B");
                }
                return invocation.callRealMethod();
            }).when(announcer).step(any(UUID.class), any(Attempt.class), any(AttemptStepDto.class));

            UUID attemptId = startAttempt(pupil);
            waitFor(atA, "the first tick reaches A");

            pause(lesson);
            await("the paused run left the ticker", () -> ticker.liveRuns() == 0);
            command(lesson, "resume");
            await("the new run R'", () -> ticker.liveRuns() == 1);

            armedB.set(true);
            releaseA.countDown();
            waitFor(atB, "the released tick R reaches B");
            await("R' waits for the lock of R", this::someBackendWaitsForALock);
            releaseB.countDown();

            awaitStatus(attemptId, "SUCCESS");
            int steps = assertStoredStepsAreThePlainRun(pupil.id(), attemptId);
            assertThat(attemptRow(attemptId).get("steps")).isEqualTo(steps);
            // the scenario really happened: the second writer met the duplicate key of the first and was retried, not parked
            assertThat(tickFailures).as("failed ticks").anyMatch(DataIntegrityViolationException.class::isInstance);
        } finally {
            armedA.set(false);
            armedB.set(false);
            release(releaseA, releaseB);
        }
    }

    @Test
    @DisplayName("I2 a pause listener that runs after the next resume: ten runs are not lost; all ten attempts settle SUCCESS and the ticker is idle again")
    void pauseListenerAfterResume_leavesNoRunParked() throws Exception {
        // red when the pool.execute(restartAllIfAdvancing) block is deleted from onPaused (all ten stay RUNNING with liveRuns 0)
        Lesson lesson = newLesson();
        List<Player> pupils = joinPupils(lesson);
        startSession(lesson);
        CountDownLatch atP = new CountDownLatch(1);
        CountDownLatch releaseP = new CountDownLatch(1);
        AtomicBoolean armedP = new AtomicBoolean(true);
        try {
            doAnswer(invocation -> {
                if (armedP.compareAndSet(true, false)) {
                    atP.countDown();
                    waitFor(releaseP, "release of the pause listener");
                }
                return invocation.callRealMethod();
            }).when(tickerSpy).onPaused(any(SessionPaused.class));
            List<UUID> ids = startAll(pupils);
            assertThat(ticker.liveRuns()).isEqualTo(PUPILS);

            // the answer of the pause waits in the after-commit listener, so it is sent on another thread
            CompletableFuture<HttpResponse<String>> pauseAnswer = http.sendAsync(
                    HttpRequest.newBuilder(uri(SESSIONS + "/" + lesson.id() + "/pause"))
                            .header("Content-Type", "application/json")
                            .header("Cookie", "nr_admin=" + lesson.admin().token() + "; XSRF-TOKEN=" + csrf)
                            .header("X-XSRF-TOKEN", csrf)
                            .POST(HttpRequest.BodyPublishers.ofString("{\"commandId\":\"" + UUID.randomUUID()
                                    + "\",\"expectedStateVersion\":" + sessionVersion(lesson.id()) + "}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            waitFor(atP, "the pause listener reaches P");

            command(lesson, "resume");
            await("the ten runs are started by the resume", () -> ticker.liveRuns() == PUPILS);
            releaseP.countDown();
            HttpResponse<String> paused = pauseAnswer.get(WAIT, TimeUnit.SECONDS);
            assertThat(paused.statusCode()).as(paused.body()).isEqualTo(200);

            for (UUID id : ids) {
                awaitStatus(id, "SUCCESS");
            }
            await("the ticker is idle", () -> ticker.liveRuns() == 0);
        } finally {
            armedP.set(false);
            release(releaseP);
        }
    }

    @Test
    @DisplayName("I3 the normal order under load: ten runs, pause, no step for three intervals, resume; every attempt has exactly the steps of the plain run")
    void pauseThenResume_underLoad_losesNoStepAndDoublesNone() throws Exception {
        // red when restartAllIfAdvancing drops the canAdvance check (runs restart while paused and steps are recorded in the pause window)
        Lesson lesson = newLesson();
        List<Player> pupils = joinPupils(lesson);
        startSession(lesson);
        List<UUID> ids = startAll(pupils);
        awaitSteps(ids.get(0), 2);

        pause(lesson);
        await("the paused runs left the ticker", () -> ticker.liveRuns() == 0);
        // a bounded wait inside the first interval: a re-check after the pause must not start the runs of a paused session
        assertThat(new CountDownLatch(1).await(200, TimeUnit.MILLISECONDS)).isFalse();
        assertThat(ticker.liveRuns()).as("no run restarted while paused").isZero();
        List<Integer> atPause = new ArrayList<>();
        for (UUID id : ids) {
            atPause.add(stepCount(id));
        }
        // a bounded wait on a latch that is never counted down: three intervals of stage 1 (400 ms) pass with no step
        assertThat(new CountDownLatch(1).await(1200, TimeUnit.MILLISECONDS)).isFalse();
        for (int i = 0; i < ids.size(); i++) {
            assertThat(stepCount(ids.get(i))).as("no step while paused, pupil " + i).isEqualTo(atPause.get(i));
        }
        assertThat(ticker.liveRuns()).isZero();

        command(lesson, "resume");

        for (UUID id : ids) {
            awaitStatus(id, "SUCCESS");
        }
        for (int i = 0; i < ids.size(); i++) {
            int steps = assertStoredStepsAreThePlainRun(pupils.get(i).id(), ids.get(i));
            assertThat(attemptRow(ids.get(i)).get("steps")).as("attempt.steps of pupil " + i).isEqualTo(steps);
        }
    }
}
