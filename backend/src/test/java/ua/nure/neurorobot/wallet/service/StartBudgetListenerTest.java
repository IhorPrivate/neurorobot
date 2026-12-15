package ua.nure.neurorobot.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.transaction.event.TransactionalEventListener;
import ua.nure.neurorobot.events.api.ParticipantJoined;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionWorld;
import ua.nure.neurorobot.wallet.RoboticsShop;
import ua.nure.neurorobot.wallet.dto.WalletReason;
import ua.nure.neurorobot.wallet.dto.WalletSourceType;
import ua.nure.neurorobot.worlds.sdk.EconomyPolicy;
import ua.nure.neurorobot.worlds.service.WorldConfigService;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

class StartBudgetListenerTest {

    private final UUID sessionId = UUID.randomUUID();
    private final UUID participantId = UUID.randomUUID();

    private LedgerWalletService ledger;
    private WorldRegistry registry;
    private StartBudgetListener listener;

    @BeforeEach
    void setUp() {
        ledger = mock(LedgerWalletService.class);
        registry = mock(WorldRegistry.class);
        SessionQuery sessionQuery = mock(SessionQuery.class);
        when(sessionQuery.world(sessionId)).thenReturn(new SessionWorld("robotics", "1.0.0", 1L));
        listener = new StartBudgetListener(ledger, new WalletCatalogue(registry, mock(WorldConfigService.class), sessionQuery));
    }

    private ParticipantJoined joined() {
        return new ParticipantJoined(sessionId, participantId, 0, Instant.parse("2026-12-10T10:00:00Z"));
    }

    @Test
    @DisplayName("U18 ParticipantJoined writes the start budget once-keyed as start; a budget of 0 writes nothing")
    void U18_onJoined_writesTheStartBudget() {
        // red when the key carries the participant id (start:<id>) or the > 0 check is removed
        var adapter = RoboticsShop.adapter(RoboticsShop.ECONOMY);
        when(registry.get("robotics", "1.0.0")).thenReturn(adapter);

        listener.onJoined(joined());

        verify(ledger).write(sessionId, participantId, 100, WalletReason.START_BUDGET, WalletSourceType.SESSION, sessionId,
                "start");

        LedgerWalletService freeLedger = mock(LedgerWalletService.class);
        var zeroAdapter = RoboticsShop.adapter(new EconomyPolicy(0, 20, 40, 15, 10));
        when(registry.get("robotics", "1.0.0")).thenReturn(zeroAdapter);
        SessionQuery sessionQuery = mock(SessionQuery.class);
        when(sessionQuery.world(sessionId)).thenReturn(new SessionWorld("robotics", "1.0.0", 1L));
        new StartBudgetListener(freeLedger, new WalletCatalogue(registry, mock(WorldConfigService.class), sessionQuery))
                .onJoined(joined());

        verifyNoInteractions(freeLedger);
    }

    @Test
    @DisplayName("U20 onJoined is a plain EventListener ordered at 50, not a transactional listener")
    void U20_onJoined_runsInTheJoinTransactionAtOrder50() throws NoSuchMethodException {
        // red when the method is annotated @TransactionalEventListener (it would run after commit) or loses its order
        Method method = StartBudgetListener.class.getMethod("onJoined", ParticipantJoined.class);

        assertThat(method.isAnnotationPresent(EventListener.class)).isTrue();
        assertThat(method.isAnnotationPresent(TransactionalEventListener.class)).isFalse();
        assertThat(method.getAnnotation(Order.class).value()).isEqualTo(50);
    }
}
