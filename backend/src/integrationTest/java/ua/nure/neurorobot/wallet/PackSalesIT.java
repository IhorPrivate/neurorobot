package ua.nure.neurorobot.wallet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.wallet.dto.WalletTransactionDto;
import ua.nure.neurorobot.wallet.service.PackPurchase;
import ua.nure.neurorobot.wallet.service.TrainingPackSales;

/** Training packs and refunds through the real beans (rows I09, I10). */
class PackSalesIT extends AbstractWalletIT {

    @Autowired
    private TrainingPackSales packSales;

    @Test
    @DisplayName("I09 train.demo sells three times at stage 1 without ledger rows; the fourth is PACK_LIMIT_REACHED")
    void I09_freePack_isLimitedPerStage() {
        // red when only paid purchases are counted: the fourth free pack is sold
        stage = 1;
        for (int i = 0; i < 3; i++) {
            PackPurchase bought = packSales.buy(readContext(participantId), "train.demo", UUID.randomUUID());
            assertThat(bought.transaction()).isNull();
            assertThat(bought.balance()).isZero();
        }

        assertThatThrownBy(() -> packSales.buy(readContext(participantId), "train.demo", UUID.randomUUID()))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.PACK_LIMIT_REACHED));

        assertThat(purchaseRows("train.demo")).isEqualTo(3);
        assertThat(ledgerRows(null)).isZero();
    }

    @Test
    @DisplayName("I10 train.small charges 30 (100 to 70); refunding the same job twice refunds once (back to 100)")
    void I10_paidPackAndRefund_areAppliedOnce() {
        // red when the refund key is random per call: the second refund pays again
        grant(100, "start");
        UUID commandId = UUID.randomUUID();

        PackPurchase bought = packSales.buy(readContext(participantId), "train.small", commandId);

        assertThat(bought.balance()).isEqualTo(70);
        assertThat(bought.transaction().amount()).isEqualTo(-30);
        assertThat(head()).isEqualTo(70);
        UUID jobId = UUID.randomUUID();

        WalletTransactionDto first = packSales.refund(participantId, jobId, 30);
        WalletTransactionDto second = packSales.refund(participantId, jobId, 30);

        assertThat(second.id()).isEqualTo(first.id());
        assertThat(ledgerRows("REFUND")).isEqualTo(1);
        assertThat(head()).isEqualTo(100);
        assertThat(ledgerSum()).isEqualTo(100L);
        assertThat(packSales.buy(readContext(participantId), "train.small", commandId).purchaseId()).isEqualTo(bought.purchaseId());
        assertThat(head()).isEqualTo(100);
    }
}
