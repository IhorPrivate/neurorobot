package ua.nure.neurorobot.wallet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.wallet.service.PackPurchase;
import ua.nure.neurorobot.wallet.service.TrainingPackSales;
import ua.nure.neurorobot.worlds.sdk.UpgradeDefinition;
import ua.nure.neurorobot.worlds.sdk.UpgradeKind;

/** Row B25: the shop of a five-level world on the real schema. */
class LevelShopIT extends AbstractWalletIT {

    private static final UpgradeDefinition STARTER = new UpgradeDefinition("train.starter", UpgradeKind.TRAINING_PACK,
            "Starter training", "60 free training episodes.", 0, List.of(3, 4, 5), 60, null, 1);
    private static final UpgradeDefinition PAID = new UpgradeDefinition(RoboticsShop.MEDIUM.key(), RoboticsShop.MEDIUM.kind(),
            RoboticsShop.MEDIUM.title(), RoboticsShop.MEDIUM.description(), RoboticsShop.MEDIUM.price(), List.of(5),
            RoboticsShop.MEDIUM.episodes(), null, null);

    @Autowired
    private TrainingPackSales packSales;

    private int purchaseStage(UUID purchaseId) {
        Integer at = jdbc.queryForObject("SELECT stage_no FROM purchases WHERE id = ?", Integer.class, purchaseId);
        return at;
    }

    // red when: the upper bound of the shop is the constant 2
    @Test
    @DisplayName("B25 the starter pack sells once per level from level 3 and a paid pack at level 5 is charged")
    void B25_shop_ofFiveLevels_onTheSchema() {
        doReturn(worldOf(5)).when(worldConfig).worldSummary(anyString(), anyString());
        doAnswer(invocation -> {
            Integer atStage = invocation.getArgument(2);
            return switch (atStage) {
                case 3, 4 -> List.of(STARTER);
                case 5 -> List.of(STARTER, PAID);
                default -> RoboticsShop.soldAt(atStage);
            };
        }).when(worldConfig).getAllowedUpgrades(anyString(), anyString(), anyInt());

        stage = 3;
        PackPurchase first = packSales.buy(readContext(participantId), "train.starter", UUID.randomUUID());

        assertThat(first.price()).isZero();
        assertThat(purchaseStage(first.purchaseId())).isEqualTo(3);
        assertThat(ledgerRows(null)).isZero();
        assertThatThrownBy(() -> packSales.buy(readContext(participantId), "train.starter", UUID.randomUUID()))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.PACK_LIMIT_REACHED));

        stage = 4;
        PackPurchase again = packSales.buy(readContext(participantId), "train.starter", UUID.randomUUID());

        assertThat(purchaseStage(again.purchaseId())).isEqualTo(4);
        assertThat(purchaseRows("train.starter")).isEqualTo(2);

        stage = 5;
        grant(100, "start");
        PackPurchase paid = packSales.buy(readContext(participantId), PAID.key(), UUID.randomUUID());

        assertThat(paid.price()).isEqualTo(50);
        assertThat(paid.balance()).isEqualTo(50);
        assertThat(head()).isEqualTo(50);
        assertThat(ledgerRows("TRAINING_PURCHASE")).isEqualTo(1);
        assertThat(purchaseStage(paid.purchaseId())).isEqualTo(5);
    }
}
