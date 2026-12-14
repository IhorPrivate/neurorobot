package ua.nure.neurorobot.training.service;

import java.time.Duration;
import java.util.function.BooleanSupplier;

/** Polling wait of the training unit tests: bounded to 20 s, 5 ms step. */
final class Await {

    private Await() {
    }

    static boolean until(BooleanSupplier condition) {
        long deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) {
                return true;
            }
            try {
                Thread.sleep(5);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return condition.getAsBoolean();
    }
}
