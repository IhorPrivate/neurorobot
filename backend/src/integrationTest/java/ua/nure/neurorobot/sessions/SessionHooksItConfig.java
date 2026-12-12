package ua.nure.neurorobot.sessions;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.EventListener;
import ua.nure.neurorobot.events.api.SessionFinished;
import ua.nure.neurorobot.events.api.SessionPaused;
import ua.nure.neurorobot.events.api.SessionStarted;
import ua.nure.neurorobot.realtime.service.SessionVersionSource;
import ua.nure.neurorobot.sessions.service.SessionLeaderboardStore;

/**
 * In-transaction listeners of the session events, as the features 07 to 12 will have them. They act only on session ids
 * that a test put into the static sets, so the extra application context of {@link SessionHooksIT} does not disturb
 * anything else. Imported by {@code SessionHooksIT} only.
 */
@TestConfiguration(proxyBeanMethods = false)
public class SessionHooksItConfig {

    /** The final table the hook stores on SessionFinished. */
    public static final String FINAL_TABLE = "{\"t\":1}";

    /** Sessions whose SessionPaused listener records the version read from {@link SessionVersionSource}. */
    public static final Set<UUID> RECORD_PAUSE_VERSION = ConcurrentHashMap.newKeySet();

    /** What the listener read, by session. */
    public static final Map<UUID, Long> PAUSE_VERSIONS = new ConcurrentHashMap<>();

    /** Sessions whose SessionStarted listener throws. */
    public static final Set<UUID> FAIL_ON_START = ConcurrentHashMap.newKeySet();

    /** Sessions whose SessionFinished listener stores {@link #FINAL_TABLE}. */
    public static final Set<UUID> STORE_ON_FINISH = ConcurrentHashMap.newKeySet();

    @Bean
    SessionHooks sessionHooks(SessionVersionSource versions, SessionLeaderboardStore store) {
        return new SessionHooks(versions, store);
    }

    /** The listeners; they run in the transaction of the command. */
    public static final class SessionHooks {

        private final SessionVersionSource versions;
        private final SessionLeaderboardStore store;

        SessionHooks(SessionVersionSource versions, SessionLeaderboardStore store) {
            this.versions = versions;
            this.store = store;
        }

        @EventListener
        public void onPaused(SessionPaused event) {
            if (RECORD_PAUSE_VERSION.contains(event.sessionId())) {
                PAUSE_VERSIONS.put(event.sessionId(), versions.currentVersion(event.sessionId()));
            }
        }

        @EventListener
        public void onStarted(SessionStarted event) {
            if (FAIL_ON_START.contains(event.sessionId())) {
                throw new IllegalStateException("hook failure on SessionStarted");
            }
        }

        @EventListener
        public void onFinished(SessionFinished event) {
            if (STORE_ON_FINISH.contains(event.sessionId())) {
                store.storeFinalLeaderboard(event.sessionId(), FINAL_TABLE);
            }
        }
    }
}
