package ua.nure.neurorobot.participants;

import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import ua.nure.neurorobot.events.api.ParticipantJoined;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.participants.service.ParticipantStateService;

/**
 * Test bean of the participants integration tests: a stand-in for a later module (models, wallet, ...) that reacts to
 * {@link ParticipantJoined} inside the join transaction at order 40, the way those modules will.
 */
@TestConfiguration(proxyBeanMethods = false)
public class ParticipantsItConfig {

    @Bean
    JoinHook joinHook(ParticipantDirectory directory, ParticipantStateService stateService) {
        return new JoinHook(directory, stateService);
    }

    /** Adds 100 to the balance of a participant whose alias starts with {@code Hook}; throws instead when {@link #failing} is set. */
    public static class JoinHook {

        /** Amount the hook adds to the balance. */
        public static final int BONUS = 100;

        /** When set, the hook throws for a {@code Hook} alias, so that the join must roll back. */
        public final AtomicBoolean failing = new AtomicBoolean();

        private final ParticipantDirectory directory;
        private final ParticipantStateService stateService;

        JoinHook(ParticipantDirectory directory, ParticipantStateService stateService) {
            this.directory = directory;
            this.stateService = stateService;
        }

        /**
         * The in-transaction hook.
         *
         * @param event the join, still uncommitted
         */
        @EventListener
        @Order(40)
        public void onJoined(ParticipantJoined event) {
            String alias = directory.get(event.participantId()).alias();
            if (alias == null || !alias.startsWith("Hook")) {
                return;
            }
            if (failing.get()) {
                throw new IllegalStateException("the join hook fails on purpose");
            }
            stateService.adjustBalance(event.participantId(), BONUS);
        }
    }
}
