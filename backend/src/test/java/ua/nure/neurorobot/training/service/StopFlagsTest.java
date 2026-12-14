package ua.nure.neurorobot.training.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Row U25: stop flag races. */
class StopFlagsTest {

    private final StopFlags flags = new StopFlags();
    private final UUID job = UUID.randomUUID();

    @Test
    @DisplayName("U25 the strongest reason wins and clear(PAUSE) leaves STAGE_CLOSED and SESSION_ENDED")
    void U25_strongestWins_clearIsExact() {
        // red when clear removes any reason, not only the named one
        assertThat(flags.peek(job)).isEqualTo(StopReason.NONE);
        flags.request(job, StopReason.NONE);
        flags.request(job, null);
        assertThat(flags.peek(job)).isEqualTo(StopReason.NONE);

        flags.request(job, StopReason.PAUSE);
        flags.request(job, StopReason.STAGE_CLOSED);
        flags.request(job, StopReason.PAUSE);
        flags.request(job, StopReason.SHUTDOWN);
        assertThat(flags.peek(job)).isEqualTo(StopReason.STAGE_CLOSED);

        flags.clear(job, StopReason.PAUSE);
        flags.clear(job, null);
        assertThat(flags.peek(job)).isEqualTo(StopReason.STAGE_CLOSED);
        flags.request(job, StopReason.SESSION_ENDED);
        flags.clear(job, StopReason.PAUSE);
        assertThat(flags.peek(job)).isEqualTo(StopReason.SESSION_ENDED);

        UUID other = UUID.randomUUID();
        flags.request(other, StopReason.PAUSE);
        flags.clear(other, StopReason.PAUSE);
        assertThat(flags.peek(other)).isEqualTo(StopReason.NONE);

        assertThat(flags.take(job)).isEqualTo(StopReason.SESSION_ENDED);
        assertThat(flags.take(job)).isEqualTo(StopReason.NONE);
    }

    @Test
    @DisplayName("U42 runUnlessRequested runs the action only while no request is stored, stores nothing, and a request waits for an action in flight")
    void U42_runUnlessRequested() throws Exception {
        // red when it is implemented as peek-then-run: the blocked-action case turns red
        int[] runs = {0};
        assertThat(flags.runUnlessRequested(job, () -> runs[0]++)).isTrue();
        assertThat(runs[0]).isEqualTo(1);
        assertThat(flags.peek(job)).isEqualTo(StopReason.NONE);

        for (StopReason reason : new StopReason[] {StopReason.PAUSE, StopReason.SHUTDOWN, StopReason.STAGE_CLOSED, StopReason.SESSION_ENDED}) {
            UUID other = UUID.randomUUID();
            flags.request(other, reason);
            assertThat(flags.runUnlessRequested(other, () -> runs[0]++)).as(reason.name()).isFalse();
            assertThat(flags.peek(other)).isEqualTo(reason);
        }
        assertThat(runs[0]).isEqualTo(1);

        CountDownLatch inside = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicReference<StopReason> seenInside = new AtomicReference<>();
        AtomicReference<Boolean> actionDone = new AtomicReference<>(false);
        UUID blocked = UUID.randomUUID();
        Thread worker = new Thread(() -> flags.runUnlessRequested(blocked, () -> {
            seenInside.set(flags.peek(blocked));
            inside.countDown();
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            actionDone.set(true);
        }));
        worker.start();
        assertThat(inside.await(20, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        AtomicReference<Boolean> doneWhenRequestReturned = new AtomicReference<>();
        Thread requester = new Thread(() -> {
            flags.request(blocked, StopReason.PAUSE);
            doneWhenRequestReturned.set(actionDone.get());
        });
        requester.start();
        requester.join(300);
        assertThat(requester.isAlive()).as("the request waits for the action in flight").isTrue();
        release.countDown();
        requester.join(20_000);
        worker.join(20_000);

        assertThat(seenInside.get()).isEqualTo(StopReason.NONE);
        assertThat(doneWhenRequestReturned.get()).isTrue();
        assertThat(flags.peek(blocked)).isEqualTo(StopReason.PAUSE);
    }
}
