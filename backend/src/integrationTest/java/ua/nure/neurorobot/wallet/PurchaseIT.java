package ua.nure.neurorobot.wallet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import ua.nure.neurorobot.participants.service.CommandOutcome;
import ua.nure.neurorobot.participants.service.PlayerContext;
import ua.nure.neurorobot.wallet.dto.PurchaseRequest;
import ua.nure.neurorobot.wallet.dto.PurchaseResponse;
import ua.nure.neurorobot.wallet.dto.ShopCatalogueResponse;
import ua.nure.neurorobot.wallet.dto.ShopItemDto;
import ua.nure.neurorobot.wallet.service.ShopService;
import ua.nure.neurorobot.wallet.service.TrainingPackSales;
import ua.nure.neurorobot.infra.error.ProblemCode;

/** Sensor purchases and the shop read on real rows (rows I07, I08, I12, I15). */
class PurchaseIT extends AbstractWalletIT {

    @Autowired
    private ShopService shopService;

    @Autowired
    private TrainingPackSales packSales;

    private CommandOutcome<PurchaseResponse> buySensor(String key) {
        return shopService.purchaseUpgrade(participantId, new PurchaseRequest(UUID.randomUUID(), 0L, key, Map.of()));
    }

    private PlayerContext context() {
        return readContext(participantId);
    }

    @Test
    @DisplayName("I07 a sensor purchase persists the purchase row, the ledger row linked to it and the two journal events")
    void I07_sensorPurchase_isPersistedWithLinksAndJournal() {
        // red when the ledger row's source_id is not the purchase id
        grant(100, "start");

        PurchaseResponse response = buySensor("sensor.hazard_ahead").body();

        assertThat(response.walletBalance()).isEqualTo(60);
        UUID purchaseId = response.purchase().id();
        Map<String, Object> purchase = jdbc.queryForMap("SELECT * FROM purchases WHERE participant_id = ?", participantId);
        assertThat(purchase.get("id")).isEqualTo(purchaseId);
        assertThat(purchase.get("stage_no")).isEqualTo(2);
        assertThat(purchase.get("price")).isEqualTo(40);
        assertThat(purchase.get("kind")).isEqualTo("SENSOR");
        assertThat(purchase.get("upgrade_key")).isEqualTo("sensor.hazard_ahead");
        assertThat(purchase.get("resulting_model_id")).isEqualTo(fixture.modelId());
        Map<String, Object> ledgerRow = jdbc.queryForMap(
                "SELECT * FROM wallet_transactions WHERE participant_id = ? AND reason = 'UPGRADE_PURCHASE'", participantId);
        assertThat(purchase.get("wallet_transaction_id")).isEqualTo(ledgerRow.get("id"));
        assertThat(ledgerRow.get("source_id")).isEqualTo(purchaseId);
        assertThat(ledgerRow.get("source_type")).isEqualTo("PURCHASE");
        assertThat(ledgerRow.get("amount")).isEqualTo(-40);
        assertThat(ledgerRow.get("balance_after")).isEqualTo(60);
        assertThat(head()).isEqualTo(60);
        assertThat(journalTypes()).containsExactly("wallet_changed", "wallet_changed", "upgrade_purchased");
        assertThat(response.purchase().walletTransactionId()).isEqualTo(ledgerRow.get("id"));
        assertThat(response.model().id()).isEqualTo(fixture.modelId());
    }

    @Test
    @DisplayName("I08 a failing extendObservations leaves no ledger row, no purchase row and the head unchanged")
    void I08_failingModelExtension_rollsTheWholePurchaseBack() {
        // red when the spend runs in its own transaction (REQUIRES_NEW): the charge survives the failure
        grant(100, "start");
        doThrow(new IllegalArgumentException("unknown observation key")).when(modelCommands).extendObservations(any(), any());

        assertThatThrownBy(() -> buySensor("sensor.hazard_ahead")).isInstanceOf(IllegalArgumentException.class);

        assertThat(ledgerRows(null)).isEqualTo(1);
        assertThat(purchaseRows(null)).isZero();
        assertThat(head()).isEqualTo(100);
    }

    @Test
    @DisplayName("I12 the catalogue after a sensor and two packs shows the counts of this stage, the owned sensor and the head")
    void I12_catalogue_readsTheRealRows() {
        // red when purchases are counted by key without the stage: the stage 1 row would be counted too
        grant(200, "start");
        jdbc.update("INSERT INTO purchases (id, participant_id, stage_no, upgrade_key, kind, price, idempotency_key) "
                + "VALUES (?, ?, 1, 'train.small', 'TRAINING_PACK', 0, 'seed-stage-1')", UUID.randomUUID(), participantId);
        buySensor("sensor.hazard_ahead");
        packSales.buy(context(), "train.small", UUID.randomUUID());
        packSales.buy(context(), "train.small", UUID.randomUUID());

        ShopCatalogueResponse catalogue = shopService.getShopCatalogue(participantId);

        assertThat(catalogue.stage()).isEqualTo(2);
        assertThat(catalogue.walletBalance()).isEqualTo(head()).isEqualTo(200 - 40 - 30 - 30);
        ShopItemDto sensor = item(catalogue, "sensor.hazard_ahead");
        assertThat(sensor.purchasedAtStage()).isEqualTo(1);
        assertThat(sensor.available()).isFalse();
        assertThat(sensor.unavailableReason()).isEqualTo(ProblemCode.UPGRADE_ALREADY_OWNED);
        ShopItemDto pack = item(catalogue, "train.small");
        assertThat(pack.purchasedAtStage()).isEqualTo(2);
        assertThat(pack.available()).isTrue();
        assertThat(item(catalogue, "sensor.bonus_side").available()).isTrue();
        assertThat(item(catalogue, "train.demo").available()).isFalse();
    }

    private static ShopItemDto item(ShopCatalogueResponse catalogue, String key) {
        return catalogue.items().stream().filter(item -> item.key().equals(key)).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("I15 ownedUpgradeKeys after a sensor and a pack lists the sensor only; a new participant has none")
    void I15_ownedUpgradeKeys_listsBoughtSensorsOnly() {
        // red when pack keys are included
        grant(200, "start");
        buySensor("sensor.hazard_ahead");
        packSales.buy(context(), "train.small", UUID.randomUUID());

        assertThat(walletService.ownedUpgradeKeys(participantId)).containsExactly("sensor.hazard_ahead");
        assertThat(walletService.ownedUpgradeKeys(UUID.randomUUID())).isEmpty();
    }
}
