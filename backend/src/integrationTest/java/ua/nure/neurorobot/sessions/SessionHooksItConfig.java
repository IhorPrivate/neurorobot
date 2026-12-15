package ua.nure.neurorobot.sessions;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.EventListener;
import ua.nure.neurorobot.events.api.SessionPaused;
import ua.nure.neurorobot.events.api.SessionStarted;
import ua.nure.neurorobot.realtime.service.SessionVersionSource;

/**
 * In-transaction listeners of the session events, as the features 07 to 12 have them (the final table of the finish is the real one of feature 12, so no hook stores one here). They act only on session ids
 * that a test put into the static sets, so the extra application context of {@link SessionHooksIT} does not disturb
 * anything else. Imported by {@code SessionHooksIT} only.
 */
@TestConfiguration(proxyBeanMethods = false)
public class SessionHooksItConfig {

    /** Sessions whose SessionPaused listener records the version read from {@link SessionVersionSource}. */
    public static final Set<UUID> RECORD_PAUSE_VERSION = ConcurrentHashMap.newKeySet();

    /** What the listener read, by session. */
    public static final Map<UUID, Long> PAUSE_VERSIONS = new ConcurrentHashMap<>();

    /** Sessions whose SessionStarted listener throws. */
    public static final Set<UUID> FAIL_ON_START = ConcurrentHashMap.newKeySet();

    @Bean
    SessionHooks sessionHooks(SessionVersionSource versions) {
        return new SessionHooks(versions);
    }

    /** The listeners; they run in the transaction of the command. */
    public static final class SessionHooks {

        private final SessionVersionSource versions;

        SessionHooks(SessionVersionSource versions) {
            this.versions = versions;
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
    }
}
