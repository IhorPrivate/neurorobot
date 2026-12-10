package ua.nure.neurorobot.wallet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.wallet.dto.PurchaseRequest;
import ua.nure.neurorobot.wallet.dto.PurchaseResponse;
import ua.nure.neurorobot.wallet.dto.WalletReason;
import ua.nure.neurorobot.wallet.dto.WalletSourceType;
import ua.nure.neurorobot.wallet.service.ShopService;

/**
 * Two threads, one start gate, every wait bounded; the assertions are on the final rows and on exactly one success,
 * never on timing (rows I05 and I06).
 */
class ConcurrencyIT extends AbstractWalletIT {

    @Autowired
    private ShopService shopService;

    /** What one thread returned: a value or the exception it threw. */
    private record Result(Object value, Throwable error) {
        boolean succeeded() {
            return error == null;
        }
    }

    private static Throwable loserOf(List<Result> results) {
        assertThat(results.stream().filter(result -> !result.succeeded()).count()).isEqualTo(1L);
        return results.stream().filter(result -> !result.succeeded()).findFirst().orElseThrow().error();
    }

    private static void assertProblem(Throwable error, ProblemCode code) {
        assertThat(error).isInstanceOf(ApiException.class);
        assertThat(((ApiException) error).code()).isEqualTo(code);
    }

    /** Runs both calls behind one latch and collects their results; every wait is bounded. */
    private List<Result> runTogether(Callable<Object> first, Callable<Object> second) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch go = new CountDownLatch(1);
            List<Future<Object>> futures = new ArrayList<>();
            for (Callable<Object> call : List.of(first, second)) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    if (!go.await(WAIT, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("start gate never opened");
                    }
                    return call.call();
                }));
            }
            assertThat(ready.await(WAIT, TimeUnit.SECONDS)).as("both threads ready").isTrue();
            go.countDown();
            List<Result> results = new ArrayList<>();
            for (Future<Object> future : futures) {
                try {
                    results.add(new Result(future.get(WAIT, TimeUnit.SECONDS), null));
                } catch (ExecutionException e) {
                    results.add(new Result(null, e.getCause()));
                }
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @DisplayName("I05 two concurrent spends of 40 from 50: one succeeds, one is INSUFFICIENT_BALANCE, the head is 10")
    void I05_doubleSpend_neverGoesNegative() throws Exception {
        // red when balance_after is computed without the guarded balance update: both spends succeed or the head is wrong
        grant(50, "start");

        List<Result> results = runTogether(
                () -> walletService.spend(participantId, 40, WalletReason.UPGRADE_PURCHASE, WalletSourceType.PURCHASE, null, "spend-a"),
                () -> walletService.spend(participantId, 40, WalletReason.UPGRADE_PURCHASE, WalletSourceType.PURCHASE, null, "spend-b"));

        assertThat(results.stream().filter(Result::succeeded).count()).isEqualTo(1L);
        assertProblem(loserOf(results), ProblemCode.INSUFFICIENT_BALANCE);
        assertThat(head()).isEqualTo(10);
        assertThat(ledgerRows("UPGRADE_PURCHASE")).isEqualTo(1);
        assertThat(ledgerSum()).isEqualTo(head());
    }

    @Test
    @DisplayName("I06 two concurrent purchases of one sensor: one 200, one UPGRADE_ALREADY_OWNED, one purchase, one charge, head 60")
    void I06_doublePurchase_isDecidedByTheDatabase() throws Exception {
        // red when the uq_sensor_once violation is not translated: the loser gets a raw violation instead of the 422 problem
        grant(100, "start");
        // Both buyers pass the "already owned" check before either one commits: whoever gets the balance row first waits in
        // extendObservations until the other has reached the balance update, so the unique index decides, not the timing.
        CountDownLatch bothAtBalance = new CountDownLatch(2);
        doAnswer(invocation -> {
            bothAtBalance.countDown();
            UUID id = invocation.getArgument(0);
            Integer delta = invocation.getArgument(1);
            return adjustBalance(id, delta);
        }).when(participantState).adjustBalance(any(), anyInt());
        doAnswer(invocation -> {
            if (!bothAtBalance.await(WAIT, TimeUnit.SECONDS)) {
                throw new IllegalStateException("the other buyer never reached the balance update");
            }
            return modelDto(fixture.modelId());
        }).when(modelCommands).extendObservations(any(), any());

        List<Result> results = runTogether(
                () -> shopService.purchaseUpgrade(participantId,
                        new PurchaseRequest(UUID.randomUUID(), 0L, "sensor.hazard_ahead", null)).body(),
                () -> shopService.purchaseUpgrade(participantId,
                        new PurchaseRequest(UUID.randomUUID(), 0L, "sensor.hazard_ahead", null)).body());

        assertThat(results.stream().filter(Result::succeeded).count()).isEqualTo(1L);
        assertThat(results.stream().filter(Result::succeeded).findFirst().orElseThrow().value())
                .isInstanceOf(PurchaseResponse.class);
        assertProblem(loserOf(results), ProblemCode.UPGRADE_ALREADY_OWNED);
        assertThat(purchaseRows("sensor.hazard_ahead")).isEqualTo(1);
        assertThat(ledgerRows("UPGRADE_PURCHASE")).isEqualTo(1);
        assertThat(head()).isEqualTo(60);
        assertThat(ledgerSum()).isEqualTo(60L);
    }
}
