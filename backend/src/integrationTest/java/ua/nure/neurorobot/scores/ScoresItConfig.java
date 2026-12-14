package ua.nure.neurorobot.scores;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import ua.nure.neurorobot.events.api.SessionFinished;

/**
 * A listener of {@code SessionFinished} at order 61, one after the one of scores (60), that throws for the sessions a
 * test put into {@link #FAIL_ON_FINISH}. It acts on those ids only. Imported by {@code FinalLeaderboardIT} only.
 */
@TestConfiguration(proxyBeanMethods = false)
public class ScoresItConfig {

    /** Sessions whose finish fails after the final table was built, stored and announced. */
    public static final Set<UUID> FAIL_ON_FINISH = ConcurrentHashMap.newKeySet();

    @Bean
    FinishFailure finishFailure() {
        return new FinishFailure();
    }

    /** The listener. */
    public static final class FinishFailure {

        @EventListener
        @Order(61)
        public void onFinished(SessionFinished event) {
            if (FAIL_ON_FINISH.contains(event.sessionId())) {
                throw new IllegalStateException("hook failure after the final table of scores");
            }
        }
    }
}
