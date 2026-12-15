package ua.nure.neurorobot.wallet;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionTemplate;
import ua.nure.neurorobot.events.api.ParticipantJoined;

/** The start budget through the real listener (row I03). */
class StartBudgetIT extends AbstractWalletIT {

    @Autowired
    private ApplicationEventPublisher publisher;

    private void join() {
        // the model module creates the INITIAL version on this event; the fixture's own versions would collide with it
        jdbc.update("DELETE FROM model_versions WHERE participant_id = ?", participantId);
        new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                publisher.publishEvent(new ParticipantJoined(sessionId, participantId, 0, Instant.now())));
    }

    @Test
    @DisplayName("I03 ParticipantJoined in a transaction writes one START_BUDGET row with key start; a second event writes nothing")
    void I03_participantJoined_grantsTheStartBudgetOnce() {
        // red when the key varies per event (for example by its time): the second event grants again
        join();

        assertThat(ledgerRows("START_BUDGET")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT idempotency_key FROM wallet_transactions WHERE participant_id = ?",
                String.class, participantId)).isEqualTo("start");
        assertThat(jdbc.queryForObject("SELECT source_id FROM wallet_transactions WHERE participant_id = ?",
                java.util.UUID.class, participantId)).isEqualTo(sessionId);
        assertThat(head()).isEqualTo(100);

        join();

        assertThat(ledgerRows(null)).isEqualTo(1);
        assertThat(head()).isEqualTo(100);
    }
}
