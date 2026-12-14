package ua.nure.neurorobot.training;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import ua.nure.neurorobot.training.dto.TrainingProgressData;

/** Rows I16, I18 and I19: the order of the queue, observed on a pool with one worker. */
@TestPropertySource(properties = "neurorobot.training.workers=1")
class TrainingWorkersOneIT extends AbstractTrainingIT {

    /** Jobs of a session in the order the pool claimed them: the RUNNING status events without a window. */
    private List<UUID> claims(Sess session) {
        return published(session.id(), "training.progress").stream().map(m -> (TrainingProgressData) m.data())
                .filter(d -> d.status().name().equals("RUNNING") && d.window() == null).map(TrainingProgressData::jobId).toList();
    }

    // red when a paused job is requeued with a new created_at: the order of the claims becomes A, B, A
    @Test
    @DisplayName("I16 a job paused at episode 2 returns to QUEUED on RESUME with its created_at and runs before the younger job")
    void I16_requeueKeepsTheOriginalPlace() throws Exception {
        Sess session = newSession();
        Player a = join(session, "Ada");
        Player b = join(session, "Bob");
        start(session);
        TrainingGate.Hold hold = gate.holdAt(2);
        UUID jobA = startJobId(a, DEMO, EXPLORER);
        await("A is held at episode 2", () -> hold.arrivals() >= 1);
        UUID jobB = startJobId(b, DEMO, EXPLORER);
        pauseSession(session);
        hold.letAll();
        awaitStatus(jobA, "PAUSED");
        assertThat(jobStatus(jobB)).isEqualTo("QUEUED");

        resumeSession(session);
        awaitStatus(jobA, "COMPLETED");
        awaitStatus(jobB, "COMPLETED");

        assertThat(claims(session)).containsExactly(jobA, jobA, jobB);
        assertThat(completedEpisodes(jobA)).isEqualTo(30);
    }

    // red when the claim orders by participant id instead of created_at: A's second job overtakes C
    @Test
    @DisplayName("I18 fairness: A, B, C queued while A runs are claimed in that order; A's next job queued later runs after C")
    void I18_fairness() throws Exception {
        Sess session = newSession();
        Player a = join(session, "Ada");
        Player b = join(session, "Bob");
        Player c = join(session, "Cy");
        start(session);
        TrainingGate.Hold hold = gate.holdEveryRunAt(1);
        UUID a1 = startJobId(a, DEMO, EXPLORER);
        await("A runs", () -> hold.arrivals() >= 1);
        UUID jobB = startJobId(b, DEMO, EXPLORER);
        UUID jobC = startJobId(c, DEMO, EXPLORER);

        hold.letOne();
        awaitStatus(a1, "COMPLETED");
        await("B runs", () -> hold.arrivals() >= 2);
        UUID a2 = startJobId(a, DEMO, EXPLORER);
        assertThat(jobStatus(a2)).isEqualTo("QUEUED");
        hold.letOne();
        awaitStatus(jobB, "COMPLETED");
        await("C runs", () -> hold.arrivals() >= 3);
        hold.letOne();
        awaitStatus(jobC, "COMPLETED");
        await("A's second job runs", () -> hold.arrivals() >= 4);
        hold.letAll();
        awaitStatus(a2, "COMPLETED");

        assertThat(claims(session)).containsExactly(a1, jobB, jobC, a2);
    }

    // red when the claim loop stops at the first job it cannot claim: the job of the active session never runs
    @Test
    @DisplayName("I19 a QUEUED job of a paused session is skipped and a later job of an active session runs")
    void I19_noHeadOfLineBlocking() throws Exception {
        Sess paused = newSession();
        Sess active = newSession(newAdmin());
        Player pausedPlayer = join(paused, "Pia");
        Player blocker = join(active, "Blo");
        Player later = join(active, "Lia");
        start(paused);
        start(active);
        TrainingGate.Hold hold = gate.holdAt(1);
        UUID blocking = startJobId(blocker, DEMO, EXPLORER);
        await("the only worker is held", () -> hold.arrivals() >= 1);
        UUID skipped = startJobId(pausedPlayer, DEMO, EXPLORER);
        pauseSession(paused);
        UUID next = startJobId(later, DEMO, EXPLORER);

        hold.letAll();
        awaitStatus(blocking, "COMPLETED");
        awaitStatus(next, "COMPLETED");

        assertThat(jobStatus(skipped)).isEqualTo("QUEUED");
        resumeSession(paused);
        awaitStatus(skipped, "COMPLETED");
    }
}
