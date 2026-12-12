package ua.nure.neurorobot.realtime;

import java.security.Principal;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.socket.messaging.SessionSubscribeEvent;
import ua.nure.neurorobot.auth.service.NrPrincipal;
import ua.nure.neurorobot.auth.service.Role;
import ua.nure.neurorobot.auth.service.RoleTokenAuthenticator;
import ua.nure.neurorobot.events.api.ParticipantConnectionChanged;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;
import java.util.UUID;

/**
 * Test beans of the realtime integration tests: fake role authenticators (so that no test logs in), a transactional
 * probe that publishes and then commits, waits or fails, and collectors of presence and subscription events.
 */
@TestConfiguration(proxyBeanMethods = false)
public class RealtimeItConfig {

    @Bean
    FakeTokenAuthenticators fakeTokenAuthenticators() {
        return new FakeTokenAuthenticators();
    }

    @Bean
    RoleTokenAuthenticator fakePlayerAuthenticator(FakeTokenAuthenticators tokens) {
        return tokens.forRole(Role.PARTICIPANT, "nr_player");
    }

    @Bean
    RoleTokenAuthenticator fakeAdminAuthenticator(FakeTokenAuthenticators tokens) {
        return tokens.forRole(Role.ADMIN, "nr_admin");
    }

    @Bean
    RoleTokenAuthenticator fakeScreenAuthenticator(FakeTokenAuthenticators tokens) {
        return tokens.forRole(Role.SCREEN, "nr_screen");
    }

    @Bean
    TxProbe txProbe(RealtimePublisher publisher, ApplicationEventPublisher events) {
        return new TxProbe(publisher, events);
    }

    @Bean
    AfterCommitCollector afterCommitCollector() {
        return new AfterCommitCollector();
    }

    @Bean
    SubscribeCollector subscribeCollector() {
        return new SubscribeCollector();
    }

    /** Issues opaque tokens for principals; the authenticators of the three roles resolve them. */
    public static class FakeTokenAuthenticators {

        private final ConcurrentHashMap<String, NrPrincipal> tokens = new ConcurrentHashMap<>();

        /** @return a new token that authenticates as the principal (for the cookie of the principal's role) */
        public String issue(NrPrincipal principal) {
            String token = UUID.randomUUID().toString();
            tokens.put(token, principal);
            return token;
        }

        /** The token stops working, like a revoked one. */
        public void revoke(String token) {
            tokens.remove(token);
        }

        RoleTokenAuthenticator forRole(Role role, String cookieName) {
            return new RoleTokenAuthenticator() {
                @Override
                public Role role() {
                    return role;
                }

                @Override
                public String cookieName() {
                    return cookieName;
                }

                @Override
                public Optional<NrPrincipal> authenticate(String rawToken) {
                    return Optional.ofNullable(tokens.get(rawToken)).filter(principal -> principal.role() == role);
                }
            };
        }
    }

    /** Transactional methods that publish and then commit, wait, or fail. */
    public static class TxProbe {

        private final RealtimePublisher publisher;
        private final ApplicationEventPublisher events;

        public TxProbe(RealtimePublisher publisher, ApplicationEventPublisher events) {
            this.publisher = publisher;
            this.events = events;
        }

        @Transactional
        public void publishAndCommit(RealtimeMessage message) {
            publisher.publishAfterCommit(message);
        }

        @Transactional
        public void publishAndWait(RealtimeMessage message, CountDownLatch entered, CountDownLatch release)
                throws InterruptedException {
            publisher.publishAfterCommit(message);
            entered.countDown();
            if (!release.await(30, TimeUnit.SECONDS)) {
                throw new IllegalStateException("the probe transaction was never released");
            }
        }

        @Transactional
        public void publishAndFail(RealtimeMessage message) {
            publisher.publishAfterCommit(message);
            throw new IllegalStateException("probe rollback");
        }

        @Transactional
        public void publishEvent(Object event) {
            events.publishEvent(event);
        }

        @Transactional
        public void publishEventAndFail(Object event) {
            events.publishEvent(event);
            throw new IllegalStateException("probe rollback");
        }
    }

    /** Presence changes as a transactional listener sees them after commit, one queue per participant. */
    public static class AfterCommitCollector {

        private final ConcurrentHashMap<UUID, LinkedBlockingQueue<ParticipantConnectionChanged>> byParticipant = new ConcurrentHashMap<>();

        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
        public void on(ParticipantConnectionChanged event) {
            queue(event.participantId()).add(event);
        }

        /** @return the queue of one participant */
        public LinkedBlockingQueue<ParticipantConnectionChanged> queue(UUID participantId) {
            return byParticipant.computeIfAbsent(participantId, id -> new LinkedBlockingQueue<>());
        }
    }

    /** SUBSCRIBE frames the server accepted, so that a test knows when a subscription is in place. */
    public static class SubscribeCollector {

        private final ConcurrentHashMap<String, LinkedBlockingQueue<String>> seen = new ConcurrentHashMap<>();

        @EventListener
        public void on(SessionSubscribeEvent event) {
            Principal user = event.getUser();
            String destination = StompHeaderAccessor.wrap(event.getMessage()).getDestination();
            if (user != null && destination != null) {
                queue(user.getName(), destination).add("subscribed");
            }
        }

        /** @return true when a subscription of the user to the destination was accepted within the time */
        public boolean await(String userName, String destination, long timeout, TimeUnit unit) throws InterruptedException {
            return queue(userName, destination).poll(timeout, unit) != null;
        }

        private LinkedBlockingQueue<String> queue(String userName, String destination) {
            return seen.computeIfAbsent(userName + "|" + destination, key -> new LinkedBlockingQueue<>());
        }
    }
}
