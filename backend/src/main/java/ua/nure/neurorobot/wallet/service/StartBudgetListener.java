package ua.nure.neurorobot.wallet.service;

import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import ua.nure.neurorobot.events.api.ParticipantJoined;
import ua.nure.neurorobot.sessions.service.SessionWorld;
import ua.nure.neurorobot.wallet.dto.WalletReason;
import ua.nure.neurorobot.wallet.dto.WalletSourceType;

/** Grants the start budget of the world's economy in the join transaction (listener order 50). */
@Component
public class StartBudgetListener {

    private static final String START_KEY = "start";

    private final LedgerWalletService ledger;
    private final WalletCatalogue catalogue;

    /**
     * @param ledger    the ledger
     * @param catalogue world economy
     */
    public StartBudgetListener(LedgerWalletService ledger, WalletCatalogue catalogue) {
        this.ledger = ledger;
        this.catalogue = catalogue;
    }

    /**
     * Writes the {@code START_BUDGET} row under the key {@code start}; nothing when the budget is 0.
     *
     * @param event a participant joined, in the same transaction
     */
    @EventListener
    @Order(50)
    public void onJoined(ParticipantJoined event) {
        SessionWorld world = catalogue.worldOfSession(event.sessionId());
        int startBudget = catalogue.economy(world.worldKey(), world.worldVersion()).startBudget();
        if (startBudget > 0) {
            ledger.write(event.sessionId(), event.participantId(), startBudget, WalletReason.START_BUDGET,
                    WalletSourceType.SESSION, event.sessionId(), START_KEY);
        }
    }
}
