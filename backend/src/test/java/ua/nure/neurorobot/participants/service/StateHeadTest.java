package ua.nure.neurorobot.participants.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Row U46: the "bumped" marker of a transaction is not visible to a nested transaction that suspends it. */
class StateHeadTest {

    private final HeadFixture fx = new HeadFixture();

    @BeforeEach
    void open() {
        fx.begin();
    }

    @AfterEach
    void close() {
        fx.end();
    }

    @Test
    @DisplayName("U46 suspend() unbinds the bumped marker (read answers the stored version), resume() binds it again (version - 1), afterCompletion unbinds")
    void u46_suspendAndResume_hideTheBumpedSetFromANestedTransaction() {
        // red when the suspend() override is deleted: a nested transaction would still read version - 1
        fx.head.bumpOnce(fx.head.lock(fx.participantId));
        assertThat(fx.state.getStateVersion()).isEqualTo(6L);
        assertThat(fx.head.read(fx.participantId).stateVersion()).isEqualTo(5L);

        List<TransactionSynchronization> registered = new ArrayList<>(TransactionSynchronizationManager.getSynchronizations());
        assertThat(registered).isNotEmpty();
        registered.forEach(TransactionSynchronization::suspend);

        assertThat(fx.head.read(fx.participantId).stateVersion()).isEqualTo(6L);

        registered.forEach(TransactionSynchronization::resume);

        assertThat(fx.head.read(fx.participantId).stateVersion()).isEqualTo(5L);

        registered.forEach(synchronization -> synchronization.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));

        assertThat(fx.head.read(fx.participantId).stateVersion()).isEqualTo(6L);
    }
}
