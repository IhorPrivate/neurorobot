package ua.nure.neurorobot.scores;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.wallet.service.PackPurchase;
import ua.nure.neurorobot.wallet.service.TrainingPackSales;

/** Rows C04 and C05: the join and the starter pack in the real five-level world. */
class FiveLevelWorldIT extends ScoresItSupport {

    private static final String STARTER = "train.starter";
    private static final String PAID = "train.small";

    @Autowired
    private TrainingPackSales packSales;

    private void openLevel(Created session, int level) throws Exception {
        ok(adminPost(SESSIONS + "/" + session.id() + "/unlock",
                unlockBody(UUID.randomUUID(), versionInDb(session.id()), level)));
    }

    private List<String> stageStatuses(Pupil pupil) {
        return jdbc.queryForList("SELECT status FROM stage_progress WHERE participant_id = ? ORDER BY stage_no", String.class,
                pupil.id());
    }

    /** A purchase the way the training module makes it: inside the player command, under the session and participant locks. */
    private PackPurchase buy(Pupil pupil, String packKey) {
        return new TransactionTemplate(transactionManager).execute(status -> {
            sessionQuery.lockForPlayerCommand(pupil.sessionId());
            return stateService.mutate(pupil.id(), context -> packSales.buy(context, packKey, UUID.randomUUID()));
        });
    }

    private int trainingCharges(Pupil pupil) {
        return jdbc.queryForObject("SELECT count(*) FROM wallet_transactions WHERE participant_id = ? AND reason = ?",
                Integer.class, pupil.id(), "TRAINING_PURCHASE");
    }

    private JsonNode shopItem(Pupil pupil, String key) throws Exception {
        HttpResponse<String> response = playerGet(pupil, PLAYER + "/shop");
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        for (JsonNode item : TREES.readTree(response.body()).path("items")) {
            if (key.equals(item.path("key").asString())) {
                return item;
            }
        }
        throw new AssertionError("no item " + key + " in " + response.body());
    }

    // red when: the join writes rows for levels 1 and 2 only
    @Test
    @DisplayName("C04 a join writes five stage rows; a late join at level 4 finds levels 1 to 3 closed and a first model of level 4")
    void C04_joinAndLateJoin_fiveRows() throws Exception {
        Created session = newSession();
        Pupil early = join(session, "Ann");

        assertThat(stageStatuses(early)).containsExactly("LOCKED", "LOCKED", "LOCKED", "LOCKED", "LOCKED");

        start(session);
        openLevel(session, 2);
        openLevel(session, 3);
        openLevel(session, 4);
        Pupil late = join(session, "Bo");

        assertThat(stageStatuses(late)).containsExactly("CLOSED", "CLOSED", "CLOSED", "OPEN", "LOCKED");
        assertThat(jdbc.queryForObject("SELECT current_stage FROM participant_state WHERE participant_id = ?", Integer.class,
                late.id())).isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT stage_no FROM model_versions WHERE participant_id = ? AND revision = 1",
                Integer.class, late.id())).isEqualTo(4);
    }

    // red when: the upper bound of the shop is the constant 2
    @Test
    @DisplayName("C05 the starter pack of the real world sells once on each of levels 3 and 4 and a paid pack is charged at level 5")
    void C05_starterPack_oncePerLevel() throws Exception {
        Created session = newSession();
        Pupil pupil = join(session, "Ann");
        start(session);
        openLevel(session, 2);

        assertThatThrownBy(() -> buy(pupil, STARTER)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.code()).isEqualTo(ProblemCode.PACK_NOT_AVAILABLE));

        openLevel(session, 3);
        JsonNode offered = shopItem(pupil, STARTER);
        assertThat(offered.path("price").asInt()).isZero();
        assertThat(offered.path("available").asBoolean()).isTrue();

        assertThat(buy(pupil, STARTER).price()).isZero();

        assertThat(trainingCharges(pupil)).isZero();
        assertThatThrownBy(() -> buy(pupil, STARTER)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.code()).isEqualTo(ProblemCode.PACK_LIMIT_REACHED));

        openLevel(session, 4);
        assertThat(buy(pupil, STARTER).price()).isZero();
        assertThat(trainingCharges(pupil)).isZero();

        openLevel(session, 5);
        PackPurchase paid = buy(pupil, PAID);

        assertThat(paid.price()).isEqualTo(30);
        assertThat(paid.balance()).isEqualTo(70);
        assertThat(trainingCharges(pupil)).isEqualTo(1);
    }
}
