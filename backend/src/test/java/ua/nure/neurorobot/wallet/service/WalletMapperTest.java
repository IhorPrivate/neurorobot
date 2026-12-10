package ua.nure.neurorobot.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import ua.nure.neurorobot.wallet.dto.PurchaseDto;
import ua.nure.neurorobot.wallet.dto.WalletReason;
import ua.nure.neurorobot.wallet.dto.WalletSourceType;
import ua.nure.neurorobot.wallet.dto.WalletTransactionDto;
import ua.nure.neurorobot.wallet.model.Purchase;
import ua.nure.neurorobot.wallet.model.WalletTransaction;
import ua.nure.neurorobot.worlds.sdk.UpgradeKind;

class WalletMapperTest {

    private static final Instant AT = Instant.parse("2026-12-10T10:00:00Z");

    @Test
    @DisplayName("U09 WalletMapper maps every field of a transaction and of a purchase, with and without ids")
    void U09_toDto_mapsEveryField() {
        // red when a field is mapped from the wrong source, for example sourceId from participantId
        UUID id = UUID.randomUUID();
        UUID participantId = UUID.randomUUID();
        UUID sourceId = UUID.randomUUID();
        WalletTransaction row = new WalletTransaction();
        ReflectionTestUtils.setField(row, "id", id);
        row.setParticipantId(participantId);
        row.setAmount(-30);
        row.setBalanceAfter(70);
        row.setReason(WalletReason.TRAINING_PURCHASE);
        row.setSourceType(WalletSourceType.PURCHASE);
        row.setSourceId(sourceId);
        row.setIdempotencyKey("purchase:x");
        row.setCreatedAt(AT);

        assertThat(WalletMapper.toDto(row)).isEqualTo(new WalletTransactionDto(id, -30, 70, WalletReason.TRAINING_PURCHASE,
                WalletSourceType.PURCHASE, sourceId, AT));

        UUID purchaseId = UUID.randomUUID();
        UUID txId = UUID.randomUUID();
        UUID modelId = UUID.randomUUID();
        Purchase purchase = new Purchase();
        purchase.setId(purchaseId);
        purchase.setParticipantId(participantId);
        purchase.setStageNo(2);
        purchase.setUpgradeKey("sensor.hazard_ahead");
        purchase.setKind(UpgradeKind.SENSOR);
        purchase.setPrice(40);
        purchase.setWalletTransactionId(txId);
        purchase.setResultingModelId(modelId);
        purchase.setCreatedAt(AT);

        assertThat(WalletMapper.toDto(purchase)).isEqualTo(new PurchaseDto(purchaseId, 2, "sensor.hazard_ahead", 40, txId, modelId, AT));

        purchase.setWalletTransactionId(null);
        purchase.setResultingModelId(null);
        purchase.setPrice(0);
        assertThat(WalletMapper.toDto(purchase)).isEqualTo(new PurchaseDto(purchaseId, 2, "sensor.hazard_ahead", 0, null, null, AT));
    }
}
