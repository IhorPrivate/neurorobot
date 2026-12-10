package ua.nure.neurorobot.wallet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.wallet.dto.WalletReason;
import ua.nure.neurorobot.wallet.dto.WalletSourceType;
import ua.nure.neurorobot.wallet.dto.WalletTransactionDto;

/** The ledger through the real beans on PostgreSQL (rows I01, I02, I11, I13). */
class LedgerIT extends AbstractWalletIT {

    private Integer balanceAfter(String key) {
        return jdbc.queryForObject("SELECT balance_after FROM wallet_transactions WHERE participant_id = ? AND idempotency_key = ?",
                Integer.class, participantId, key);
    }

    @Test
    @DisplayName("I01 grant 100, spend 30, grant 20: balance_after 100/70/90 and the head equals the sum and the newest row")
    void I01_threeWrites_keepLedgerAndHeadConsistent() {
        // red when balance_after is computed from the sum before the write instead of from the head the write produced
        walletService.grant(participantId, 100, WalletReason.START_BUDGET, WalletSourceType.SESSION, sessionId, "k1");
        walletService.spend(participantId, 30, WalletReason.TRAINING_PURCHASE, WalletSourceType.PURCHASE, null, "k2");
        walletService.grant(participantId, 20, WalletReason.REFUND, WalletSourceType.TRAINING_JOB, null, "k3");

        assertThat(ledgerRows(null)).isEqualTo(3);
        assertThat(balanceAfter("k1")).isEqualTo(100);
        assertThat(balanceAfter("k2")).isEqualTo(70);
        assertThat(balanceAfter("k3")).isEqualTo(90);
        assertThat(head()).isEqualTo(90);
        assertThat(ledgerSum()).isEqualTo(90L);
        assertThat(walletService.balance(participantId)).isEqualTo(90);
        assertThat(walletService.history(participantId).get(0).balanceAfter()).isEqualTo(90);
    }

    @Test
    @DisplayName("I02 the same grant key in two transactions writes one row and moves the head once")
    void I02_sameKeyTwice_isAppliedOnce() {
        // red when the key lookup is skipped: the unique constraint fails or the head moves twice
        WalletTransactionDto first = walletService.grant(participantId, 50, WalletReason.START_BUDGET,
                WalletSourceType.SESSION, sessionId, "once");
        WalletTransactionDto second = walletService.grant(participantId, 50, WalletReason.START_BUDGET,
                WalletSourceType.SESSION, sessionId, "once");

        assertThat(second.id()).isEqualTo(first.id());
        assertThat(ledgerRows(null)).isEqualTo(1);
        assertThat(head()).isEqualTo(50);
    }

    @Test
    @DisplayName("I11 201 grants: history holds the newest 200 rows, newest first, and the balance is the full sum")
    void I11_history_isCappedAt200AndNewestFirst() {
        // red when the history query loses its top-200 limit or its newest-first order
        for (int i = 1; i <= 201; i++) {
            walletService.grant(participantId, 5, WalletReason.REFUND, WalletSourceType.TRAINING_JOB, null, "g" + i);
        }

        List<WalletTransactionDto> history = walletService.history(participantId);

        assertThat(history).hasSize(200);
        List<Integer> expected = new ArrayList<>();
        for (int balance = 1005; balance >= 10; balance -= 5) {
            expected.add(balance);
        }
        assertThat(history).extracting(WalletTransactionDto::balanceAfter).containsExactlyElementsOf(expected);
        assertThat(walletService.balance(participantId)).isEqualTo(201 * 5);
        assertThat(head()).isEqualTo(201 * 5);
    }

    @Test
    @DisplayName("I13 a direct UPDATE of a ledger row is rejected by the append-only trigger")
    void I13_ledgerRows_cannotBeUpdated() {
        // red when trg_wallet_transactions_append_only is dropped
        walletService.grant(participantId, 10, WalletReason.START_BUDGET, WalletSourceType.SESSION, sessionId, "frozen");

        assertThatThrownBy(() -> jdbc.update("UPDATE wallet_transactions SET amount = 99 WHERE participant_id = ?", participantId))
                .hasMessageContaining("append-only");

        assertThat(ledgerSum()).isEqualTo(10L);
    }
}
