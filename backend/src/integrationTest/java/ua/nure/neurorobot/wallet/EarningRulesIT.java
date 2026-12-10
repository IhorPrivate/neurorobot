package ua.nure.neurorobot.wallet;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import ua.nure.neurorobot.wallet.service.AttemptRewardInput;
import ua.nure.neurorobot.wallet.service.AttemptRewards;

/** The earning rules through the real beans (row I04). */
class EarningRulesIT extends AbstractWalletIT {

    @Autowired
    private AttemptRewards rewards;

    @Test
    @DisplayName("I04 a first success pays 60, the same input again pays 0 and the rows stay unchanged")
    void I04_grantForAttempt_isIdempotent() {
        // red when every amount is summed whether the row was created or found: the second call returns 60
        AttemptRewardInput input = new AttemptRewardInput(UUID.randomUUID(), 1, true, true, true, false, List.of());

        int first = rewards.grantForAttempt(participantId, input);

        assertThat(first).isEqualTo(60);
        assertThat(ledgerRows(null)).isEqualTo(2);
        assertThat(head()).isEqualTo(60);

        int again = rewards.grantForAttempt(participantId, input);

        assertThat(again).isZero();
        assertThat(ledgerRows(null)).isEqualTo(2);
        assertThat(head()).isEqualTo(60);
        assertThat(ledgerRows("ATTEMPT_PARTICIPATION")).isEqualTo(1);
        assertThat(ledgerRows("FIRST_SUCCESS")).isEqualTo(1);
    }
}
