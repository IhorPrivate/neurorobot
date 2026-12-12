package ua.nure.neurorobot.sessions.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.sessions.dto.SessionStatus;

/** Rows U07 to U09: the lesson clock keeps running during a pause, the game clock stops. */
class DefaultSessionClockTest {

    private static final Instant T0 = Instant.parse("2026-12-10T10:00:00Z");

    /** A clock the test moves by hand. */
    private static final class TestClock extends Clock {

        private Instant now;

        TestClock(Instant now) {
            this.now = now;
        }

        void set(Instant instant) {
            this.now = instant;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final TestClock testClock = new TestClock(T0);
    private final DefaultSessionClock clock = new DefaultSessionClock(testClock);

    private static SessionTiming running(Instant startedAt, long pauseTotalMs) {
        return new SessionTiming(startedAt, null, false, null, pauseTotalMs);
    }

    private static SessionTiming pausedSince(Instant startedAt, Instant pauseStartedAt, long pauseTotalMs) {
        return new SessionTiming(startedAt, null, true, pauseStartedAt, pauseTotalMs);
    }

    // red when: a missing start is not 0, pauses are subtracted from the lesson budget, or the end is ignored
    // (the elapsed time keeps growing after the session ended)
    @Test
    void U07_elapsedMs_zeroBeforeStart_includesPauses_fixedAfterEnd() {
        assertThat(clock.elapsedMs(new SessionTiming(null, null, false, null, 0L))).isZero();
        testClock.set(T0.plusSeconds(90));
        assertThat(clock.elapsedMs(new SessionTiming(null, null, false, null, 0L))).as("never started").isZero();

        assertThat(clock.elapsedMs(running(T0, 0L))).isEqualTo(90_000L);
        assertThat(clock.elapsedMs(running(T0, 30_000L))).as("finished pauses stay in the lesson budget").isEqualTo(90_000L);
        assertThat(clock.elapsedMs(pausedSince(T0, T0.plusSeconds(60), 5_000L))).as("a running pause stays in it too").isEqualTo(90_000L);

        SessionTiming ended = new SessionTiming(T0, T0.plusSeconds(60), false, null, 0L);
        testClock.set(T0.plusSeconds(3_600));
        assertThat(clock.elapsedMs(ended)).as("fixed at the end").isEqualTo(60_000L);

        testClock.set(T0.minusSeconds(5));
        assertThat(clock.elapsedMs(running(T0, 0L))).as("a start in the future never gives a negative time").isZero();
    }

    // red when: the running pause is not subtracted (effective equals elapsed while paused), finished pauses are not
    // subtracted, the value moves while paused, or it does not continue from the frozen value after the resume
    @Test
    void U08_effectiveElapsedMs_excludesFinishedAndRunningPause_frozenWhilePaused_continuesAfterResume() {
        testClock.set(T0.plusSeconds(100));
        assertThat(clock.effectiveElapsedMs(running(T0, 10_000L))).as("finished pause").isEqualTo(90_000L);

        SessionTiming paused = pausedSince(T0, T0.plusSeconds(60), 0L);
        testClock.set(T0.plusSeconds(70));
        long atPauseTenSeconds = clock.effectiveElapsedMs(paused);
        testClock.set(T0.plusSeconds(80));
        long atPauseTwentySeconds = clock.effectiveElapsedMs(paused);

        assertThat(atPauseTenSeconds).isEqualTo(60_000L);
        assertThat(atPauseTwentySeconds).as("frozen while paused").isEqualTo(60_000L);
        assertThat(clock.elapsedMs(paused)).as("the lesson budget goes on").isEqualTo(80_000L);

        SessionTiming resumed = running(T0, 20_000L);
        assertThat(clock.effectiveElapsedMs(resumed)).as("at the resume").isEqualTo(60_000L);
        testClock.set(T0.plusSeconds(90));
        assertThat(clock.effectiveElapsedMs(resumed)).as("ten seconds after the resume").isEqualTo(70_000L);

        testClock.set(T0.plusSeconds(200));
        SessionTiming endedWhilePaused = new SessionTiming(T0, T0.plusSeconds(75), true, T0.plusSeconds(60), 0L);
        assertThat(clock.effectiveElapsedMs(endedWhilePaused)).as("a running pause ends with the session").isEqualTo(60_000L);
        SessionTiming pausedWithoutStart = new SessionTiming(T0, null, true, null, 0L);
        assertThat(clock.effectiveElapsedMs(pausedWithoutStart)).as("no pause start, no running pause").isEqualTo(200_000L);
        assertThat(clock.effectiveElapsedMs(running(T0, 500_000L))).as("never below zero").isZero();
    }

    // red when: canAdvance ignores the pause, isFrozen ignores the status, or the deadline is not empty
    @Test
    void U09_isFrozenAndCanAdvance_perState_deadlineIsEmpty() {
        SessionState lobby = new SessionState(SessionStatus.LOBBY, 0, false, 0L);
        SessionState active = new SessionState(SessionStatus.ACTIVE, 1, false, 1L);
        SessionState paused = new SessionState(SessionStatus.ACTIVE, 1, true, 2L);
        SessionState finished = new SessionState(SessionStatus.FINISHED, 3, false, 3L);
        SessionState cancelled = new SessionState(SessionStatus.CANCELLED, 1, false, 3L);

        assertThat(clock.isFrozen(lobby)).isTrue();
        assertThat(clock.canAdvance(lobby)).isFalse();
        assertThat(clock.isFrozen(active)).isFalse();
        assertThat(clock.canAdvance(active)).isTrue();
        assertThat(clock.isFrozen(paused)).isTrue();
        assertThat(clock.canAdvance(paused)).isFalse();
        assertThat(clock.isFrozen(finished)).isTrue();
        assertThat(clock.canAdvance(finished)).isFalse();
        assertThat(clock.isFrozen(cancelled)).isTrue();
        assertThat(clock.canAdvance(cancelled)).isFalse();
        assertThat(clock.getStageDeadline(active, running(T0, 0L))).isEmpty();
        assertThat(clock.getStageDeadline(paused, pausedSince(T0, T0, 0L))).isEmpty();
        assertThat(clock.now()).isEqualTo(T0);
    }
}
