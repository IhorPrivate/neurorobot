package ua.nure.neurorobot.training;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Rows I01 to I04 and I17: the start command of training. */
class StartTrainingIT extends AbstractTrainingIT {

    private static final String TRAIN = "/api/v1/player/train";

    // red when setActiveTraining is forgotten (activeJob stays null while the job runs) or the receipt, purchase or journal row is missing
    @Test
    @DisplayName("I01 stage 1 train.demo: 202 QUEUED, version + 1, one receipt, one free purchase, training_started row; the job completes")
    void I01_startDemo_flow() throws Exception {
        Sess session = newSession();
        Player player = join(session, "Ada");
        start(session);
        TrainingGate.Hold hold = gate.holdAt(1);
        long before = version(player);

        Json answer = startJob(player, DEMO, EXPLORER);
        UUID jobId = answer.get("job").get("id").uuid();

        assertThat(answer.get("stateVersion").number()).isEqualTo(before + 1);
        assertThat(answer.get("job").get("status").text()).isEqualTo("QUEUED");
        assertThat(answer.get("job").get("requestedEpisodes").number()).isEqualTo(30);
        assertThat(answer.get("walletBalance").number()).isEqualTo(100);
        assertThat(answer.get("transaction").isNull()).isTrue();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM command_receipts WHERE participant_id = ? AND command_type = 'START_TRAINING'",
                Long.class, player.id())).isEqualTo(1L);
        assertThat(purchaseCount(player.id())).isEqualTo(1L);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM wallet_transactions WHERE participant_id = ? AND reason = 'TRAINING_PURCHASE'",
                Long.class, player.id())).isZero();
        assertThat(journalTypes(player)).contains("training_started");
        await("the job is held", () -> hold.arrivals() >= 1);
        assertThat(activeJob(player)).isEqualTo(jobId);
        assertThat(jobStatus(jobId)).isEqualTo("RUNNING");

        hold.letAll();
        awaitStatus(jobId, "COMPLETED");
        assertThat(activeJob(player)).isNull();
        assertThat(completedEpisodes(jobId)).isEqualTo(30);
    }

    // red when canTrain is skipped (a second job is accepted) or a refusal charges or stores something
    @Test
    @DisplayName("I02 a second start while unfinished answers TRAINING_ACTIVE, a paused session SESSION_PAUSED, a lobby SESSION_NOT_ACTIVE; none charges")
    void I02_guards() throws Exception {
        Sess session = newSession();
        Player busy = join(session, "Busy");
        Player idle = join(session, "Idle");
        Sess lobby = newSession(newAdmin());
        Player waiting = join(lobby, "Waiting");
        start(session);
        TrainingGate.Hold hold = gate.holdAt(1);
        UUID jobId = startJobId(busy, DEMO, EXPLORER);
        await("the job is held", () -> hold.arrivals() >= 1);

        problem(train(busy, DEMO, EXPLORER), 409, "TRAINING_ACTIVE");
        problem(train(waiting, DEMO, EXPLORER), 409, "SESSION_NOT_ACTIVE");
        pauseSession(session);
        problem(train(idle, DEMO, EXPLORER), 409, "SESSION_PAUSED");

        assertThat(jobCount(busy.id())).isEqualTo(1L);
        assertThat(jobCount(idle.id())).isZero();
        assertThat(jobCount(waiting.id())).isZero();
        assertThat(purchaseCount(busy.id()) + purchaseCount(idle.id()) + purchaseCount(waiting.id())).isEqualTo(1L);
        assertThat(balance(busy) + balance(idle) + balance(waiting)).isEqualTo(300);
        assertThat(jobStatus(jobId)).isEqualTo("RUNNING");
        hold.letAll();
    }

    // red when the handler runs without the pipeline: no replay header, a second job, a second purchase or no conflict answer
    @Test
    @DisplayName("I03 the same commandId twice replays; another body with it is COMMAND_ID_REUSED; a stale version is a conflict with currentStateVersion")
    void I03_idempotency() throws Exception {
        Sess session = newSession();
        Player player = join(session, "Ada");
        start(session);
        UUID command = UUID.randomUUID();
        String body = trainBody(command, version(player), DEMO, EXPLORER);

        HttpResponse<String> first = playerPost(player, TRAIN, body);
        HttpResponse<String> replay = playerPost(player, TRAIN, body);

        assertThat(first.statusCode()).as(first.body()).isEqualTo(202);
        assertThat(replay.statusCode()).as(replay.body()).isEqualTo(202);
        assertThat(first.headers().firstValue("Idempotent-Replay")).isEmpty();
        assertThat(replay.headers().firstValue("Idempotent-Replay")).hasValue("true");
        assertThat(parseJson(replay.body())).isEqualTo(parseJson(first.body()));
        assertThat(jobCount(player.id())).isEqualTo(1L);
        assertThat(purchaseCount(player.id())).isEqualTo(1L);
        // the job of the first request ends in the background and bumps the version: read the version only after it
        await("the DEMO job to finish", () -> activeJob(player) == null);

        problem(playerPost(player, TRAIN, trainBody(command, version(player), DEMO, "CAUTIOUS")), 409, "COMMAND_ID_REUSED");

        long current = stateVersionInDb(player);
        Json conflict = problem(playerPost(player, TRAIN, trainBody(UUID.randomUUID(), current - 1, DEMO, EXPLORER)), 409,
                "STATE_VERSION_CONFLICT");
        assertThat(conflict.get("currentStateVersion").number()).isEqualTo(current);
        assertThat(jobCount(player.id())).isEqualTo(1L);
    }

    // red when canTrain is skipped and the unique-index violation is not mapped: a second job, a 500 or two charges
    @Test
    @DisplayName("I04 eight racing starts while the first job runs: one 202, every other 409, never 500; one job, one charge")
    void I04_racingStarts() throws Exception {
        Sess session = newSession();
        Player player = join(session, "Racer");
        start(session);
        unlockStage2(session);
        TrainingGate.Hold hold = gate.holdAt(1);
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<String>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Callable<String> attempt = () -> {
                go.await();
                String last = "none";
                for (int round = 0; round < 3; round++) {
                    HttpResponse<String> response = train(player, SMALL, EXPLORER);
                    last = response.statusCode() + (response.statusCode() == 202 ? "" : ":" + json(response.body()).get("code").text());
                    if (!last.endsWith("STATE_VERSION_CONFLICT")) {
                        return last;
                    }
                }
                return last;
            };
            results.add(pool.submit(attempt));
        }
        go.countDown();
        List<String> outcomes = new ArrayList<>();
        for (Future<String> result : results) {
            outcomes.add(result.get(WAIT, TimeUnit.SECONDS));
        }
        pool.shutdown();

        assertThat(outcomes.stream().filter("202"::equals).count()).as(outcomes.toString()).isEqualTo(1L);
        assertThat(outcomes.stream().filter(o -> !"202".equals(o)).toList())
                .allMatch(o -> o.equals("409:TRAINING_ACTIVE") || o.equals("409:STATE_VERSION_CONFLICT"), outcomes.toString());
        assertThat(jobCount(player.id())).isEqualTo(1L);
        assertThat(purchaseCount(player.id())).isEqualTo(1L);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM wallet_transactions WHERE participant_id = ? AND reason = 'TRAINING_PURCHASE'",
                Long.class, player.id())).isEqualTo(1L);
        assertThat(balance(player)).isEqualTo(70);
        hold.letAll();
    }

    // red when the job is created before buy (a refused pack leaves a job) or the limit does not count a failed job
    @Test
    @DisplayName("I17 INSUFFICIENT_BALANCE and PACK_LIMIT_REACHED (a failed pack counts) leave no job and no charge")
    void I17_walletLimits() throws Exception {
        Sess session = newSession();
        Player limited = join(session, "Limited");
        Player poor = join(session, "Poor");
        start(session);

        gate.failWith(new ArithmeticException("simulated"));
        UUID failed = startJobId(limited, DEMO, EXPLORER);
        awaitStatus(failed, "FAILED");
        gate.reset();
        gate.endEarlyAfter(1);
        for (int i = 0; i < 2; i++) {
            awaitStatus(startJobId(limited, DEMO, EXPLORER), "COMPLETED");
        }
        problem(train(limited, DEMO, EXPLORER), 422, "PACK_LIMIT_REACHED");
        assertThat(jobCount(limited.id())).isEqualTo(3L);
        assertThat(purchaseCount(limited.id())).isEqualTo(3L);
        assertThat(balance(limited)).isEqualTo(100);

        unlockStage2(session);
        for (int i = 0; i < 3; i++) {
            awaitStatus(startJobId(poor, SMALL, EXPLORER), "COMPLETED");
        }
        assertThat(balance(poor)).isEqualTo(10);
        problem(train(poor, SMALL, EXPLORER), 422, "INSUFFICIENT_BALANCE");
        assertThat(jobCount(poor.id())).isEqualTo(3L);
        assertThat(purchaseCount(poor.id())).isEqualTo(3L);
        assertThat(balance(poor)).isEqualTo(10);
    }
}
