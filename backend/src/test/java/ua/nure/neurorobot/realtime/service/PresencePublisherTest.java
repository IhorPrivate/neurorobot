package ua.nure.neurorobot.realtime.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import ua.nure.neurorobot.events.api.ParticipantConnectionChanged;

/** Row U32. */
class PresencePublisherTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");

    // U32: goes red when the event is published outside the template, or the propagation is not REQUIRES_NEW.
    @Test
    void U32_changed_publishesInsideARequiresNewTransactionWithTheClockTime() {
        ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
        PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
        TransactionStatus status = new SimpleTransactionStatus();
        when(transactions.getTransaction(any())).thenReturn(status);
        PresencePublisher presence = new PresencePublisher(events, transactions, Clock.fixed(NOW, ZoneOffset.UTC));
        UUID sessionId = UUID.randomUUID();
        UUID participantId = UUID.randomUUID();

        presence.changed(sessionId, participantId, true);

        ArgumentCaptor<TransactionDefinition> definition = ArgumentCaptor.forClass(TransactionDefinition.class);
        InOrder order = inOrder(transactions, events);
        order.verify(transactions).getTransaction(definition.capture());
        order.verify(events).publishEvent((Object) new ParticipantConnectionChanged(sessionId, participantId, true, NOW));
        order.verify(transactions).commit(status);
        assertThat(definition.getValue().getPropagationBehavior()).isEqualTo(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }
}
