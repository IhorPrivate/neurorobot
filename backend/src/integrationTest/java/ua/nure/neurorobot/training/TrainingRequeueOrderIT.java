package ua.nure.neurorobot.training;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import ua.nure.neurorobot.training.dto.TrainingProgressData;
import ua.nure.neurorobot.training.service.JobStore;

/**
 * Row I28: the gap between the committed RESUME and the requeue of the paused job, held open on purpose. The spy on
 * {@link JobStore} gives the class its own application context.
 */
@TestPropertySource(properties = {"neurorobot.training.workers=1", "neurorobot.training.idle-poll-ms=20"})
class TrainingRequeueOrderIT extends AbstractTrainingIT {

    private static final long HOLD_SECONDS = 10;

    @MockitoSpyBean
    private JobStore storeSpy;

    /** Jobs of a session in the order the pool claimed them: the RUNNING status events without a window. */
    private List<UUID> claims(Sess session) {
        return published(session.id(), "training.progress").stream().map(m -> (TrainingProgressData) m.data())
                .filter(d -> d.status().name().equals("RUNNING") && d.window() == null).map(TrainingProgressData::jobId).toList();
    }

    // red when tryClaim drops the firstInLine check: the walk inside the held requeue claims B, the claims are A, B, A
    @Test
    @DisplayName("I28 the requeue after RESUME is held until the dispatcher walked the queue twice: the paused job A still runs before the younger job B")
    void I28_requeueHeldOpen_keepsTheOriginalPlace() throws Exception {
        Sess session = newSession();
        Player a = join(session, "Ada");
        Player b = join(session, "Bob");
        start(session);
        Semaphore walks = new Semaphore(0);
        AtomicBoolean armed = new AtomicBoolean(false);
        try {
            doAnswer(invocation -> {
                try {
                    return invocation.callRealMethod();
                } finally {
                    walks.release();
                }
            }).when(storeSpy).claimNext();
            doAnswer(invocation -> {
                if (armed.compareAndSet(true, false)) {
                    // the resume is committed; hold the requeue until two walks of the queue finished after this point
                    walks.drainPermits();
                    assertThat(walks.tryAcquire(2, HOLD_SECONDS, TimeUnit.SECONDS))
                            .as("two walks of the queue while the requeue is held").isTrue();
                }
                return invocation.callRealMethod();
            }).when(storeSpy).requeuePaused(any(UUID.class));

            TrainingGate.Hold hold = gate.holdAt(2);
            UUID jobA = startJobId(a, DEMO, EXPLORER);
            await("A is held at episode 2", () -> hold.arrivals() >= 1);
            UUID jobB = startJobId(b, DEMO, EXPLORER);
            pauseSession(session);
            hold.letAll();
            awaitStatus(jobA, "PAUSED");
            assertThat(jobStatus(jobB)).isEqualTo("QUEUED");

            armed.set(true);
            resumeSession(session);
            awaitStatus(jobA, "COMPLETED");
            awaitStatus(jobB, "COMPLETED");

            assertThat(claims(session)).containsExactly(jobA, jobA, jobB);
            assertThat(completedEpisodes(jobA)).isEqualTo(30);
        } finally {
            armed.set(false);
            walks.release(1_000);
        }
    }
}
