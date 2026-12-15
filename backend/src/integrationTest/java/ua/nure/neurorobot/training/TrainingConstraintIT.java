package ua.nure.neurorobot.training;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** Row I05: the database refuses what the service layer would never write. */
class TrainingConstraintIT extends AbstractTrainingIT {

    private void insert(Player player, String key, String status, UUID outputModel) {
        jdbc.update("INSERT INTO training_jobs (participant_id, stage_no, input_model_id, output_model_id, pack_key, strategy, status, "
                        + "requested_episodes, completed_episodes, cost, seed, config, idempotency_key, finished_at) "
                        + "VALUES (?, 1, ?, ?, 'train.demo', 'EXPLORER', ?, 30, 0, 0, 7, '{}'::jsonb, ?, "
                        + "CASE WHEN ? IN ('COMPLETED', 'FAILED', 'CANCELLED') THEN now() ELSE NULL END)",
                player.id(), currentModel(player), outputModel, status, key, status);
    }

    // red when a throwaway migration drops uq_one_active_training_per_player or ck_training_output
    @Test
    @DisplayName("I05 a second unfinished row and an output model on a FAILED row are rejected by the database")
    void I05_constraints() throws Exception {
        Sess session = newSession();
        Player player = join(session, "Ada");
        insert(player, "first", "PAUSED", null);

        assertThatThrownBy(() -> insert(player, "second", "RUNNING", null))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_one_active_training_per_player");
        assertThatThrownBy(() -> insert(player, "third", "FAILED", currentModel(player)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_training_output");

        // the same two rows are fine once they do not break a rule
        insert(player, "fourth", "FAILED", null);
        insert(player, "fifth", "COMPLETED", currentModel(player));
    }
}
