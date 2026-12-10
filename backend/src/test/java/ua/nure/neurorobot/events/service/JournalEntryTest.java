package ua.nure.neurorobot.events.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.events.api.AttemptFinished;
import ua.nure.neurorobot.events.api.AttemptStarted;
import ua.nure.neurorobot.events.api.LeaderboardChanged;
import ua.nure.neurorobot.events.api.ModelVersionCreated;
import ua.nure.neurorobot.events.api.ParticipantConnectionChanged;
import ua.nure.neurorobot.events.api.ParticipantJoined;
import ua.nure.neurorobot.events.api.ParticipantRecovered;
import ua.nure.neurorobot.events.api.SessionCancelled;
import ua.nure.neurorobot.events.api.SessionCreated;
import ua.nure.neurorobot.events.api.SessionFinished;
import ua.nure.neurorobot.events.api.SessionPaused;
import ua.nure.neurorobot.events.api.SessionResumed;
import ua.nure.neurorobot.events.api.SessionStarted;
import ua.nure.neurorobot.events.api.StageUnlocked;
import ua.nure.neurorobot.events.api.TrainingFinished;
import ua.nure.neurorobot.events.api.TrainingStarted;
import ua.nure.neurorobot.events.api.UpgradePurchased;
import ua.nure.neurorobot.events.api.WalletChanged;

/** The journal table of architecture section c.6, one assertion per row. */
class JournalEntryTest {

    private static final UUID SESSION = UUID.randomUUID();
    private static final UUID ADMIN = UUID.randomUUID();
    private static final UUID PLAYER = UUID.randomUUID();
    private static final UUID OTHER = UUID.randomUUID();
    private static final Instant AT = Instant.parse("2026-12-10T10:00:00Z");

    @Test
    void sessionEvents_areAdminEntriesWithoutParticipant() {
        assertThat(JournalEntry.of(new SessionCreated(SESSION, ADMIN, 0, "robotics", "1.0.0", AT)))
                .isEqualTo(new JournalEntry("session_created", "ADMIN", null));
        assertThat(JournalEntry.of(new SessionStarted(SESSION, ADMIN, 1, AT)))
                .isEqualTo(new JournalEntry("session_started", "ADMIN", null));
        assertThat(JournalEntry.of(new SessionPaused(SESSION, ADMIN, 2, AT)))
                .isEqualTo(new JournalEntry("session_paused", "ADMIN", null));
        assertThat(JournalEntry.of(new SessionResumed(SESSION, ADMIN, 3, 1500, AT)))
                .isEqualTo(new JournalEntry("session_resumed", "ADMIN", null));
        assertThat(JournalEntry.of(new SessionFinished(SESSION, ADMIN, 5, 2, AT)))
                .isEqualTo(new JournalEntry("session_finished", "ADMIN", null));
    }

    @Test
    void stageUnlocked_namesTheClosedStage() {
        assertThat(JournalEntry.of(new StageUnlocked(SESSION, ADMIN, 4, 1, 2, AT)).eventType()).isEqualTo("stage1_completed");
        assertThat(JournalEntry.of(new StageUnlocked(SESSION, ADMIN, 4, 2, 3, AT)).eventType()).isEqualTo("stage2_completed");
    }

    @Test
    void sessionCancelled_isSystemWhenNoAdminActed() {
        assertThat(JournalEntry.of(new SessionCancelled(SESSION, ADMIN, 5, 1, AT)))
                .isEqualTo(new JournalEntry("session_cancelled", "ADMIN", null));
        assertThat(JournalEntry.of(new SessionCancelled(SESSION, null, 5, 0, AT)))
                .isEqualTo(new JournalEntry("session_cancelled", "SYSTEM", null));
    }

    @Test
    void participantEvents_carryTheParticipant() {
        assertThat(JournalEntry.of(new ParticipantJoined(SESSION, PLAYER, 0, AT)))
                .isEqualTo(new JournalEntry("participant_joined", "PLAYER", PLAYER));
        assertThat(JournalEntry.of(new ParticipantRecovered(SESSION, PLAYER, AT)))
                .isEqualTo(new JournalEntry("participant_reconnected", "PLAYER", PLAYER));
        assertThat(JournalEntry.of(new ParticipantConnectionChanged(SESSION, PLAYER, true, AT)))
                .isEqualTo(new JournalEntry("participant_online", "SYSTEM", PLAYER));
        assertThat(JournalEntry.of(new ParticipantConnectionChanged(SESSION, PLAYER, false, AT)))
                .isEqualTo(new JournalEntry("participant_offline", "SYSTEM", PLAYER));
    }

    @Test
    void modelVersionCreated_dependsOnTheOrigin() {
        assertThat(JournalEntry.of(model("ARCHITECTURE"))).isEqualTo(new JournalEntry("architecture_changed", "PLAYER", PLAYER));
        assertThat(JournalEntry.of(model("MANUAL_WEIGHTS"))).isEqualTo(new JournalEntry("weight_changed", "PLAYER", PLAYER));
        assertThat(JournalEntry.of(model("ROLLBACK"))).isEqualTo(new JournalEntry("model_created", "PLAYER", PLAYER));
        assertThat(JournalEntry.of(model("UPGRADE"))).isEqualTo(new JournalEntry("model_created", "PLAYER", PLAYER));
        assertThat(JournalEntry.of(model("INITIAL"))).isEqualTo(new JournalEntry("model_created", "SYSTEM", PLAYER));
        assertThat(JournalEntry.of(model("TRAINED"))).isEqualTo(new JournalEntry("model_created", "SYSTEM", PLAYER));
    }

    @Test
    void trainingEvents() {
        assertThat(JournalEntry.of(new TrainingStarted(SESSION, PLAYER, OTHER, "EXPLORER", "train.small", 40, 30, AT)))
                .isEqualTo(new JournalEntry("training_started", "PLAYER", PLAYER));
        assertThat(JournalEntry.of(new TrainingFinished(SESSION, PLAYER, OTHER, "COMPLETED", 40, OTHER, AT)))
                .isEqualTo(new JournalEntry("training_completed", "SYSTEM", PLAYER));
    }

    @Test
    void attemptEvents_dependOnTheStatus() {
        assertThat(JournalEntry.of(new AttemptStarted(SESSION, PLAYER, OTHER, 1, 1, OTHER, AT)))
                .isEqualTo(new JournalEntry("attempt_started", "PLAYER", PLAYER));
        assertThat(JournalEntry.of(finished("SUCCESS"))).isEqualTo(new JournalEntry("attempt_finished", "SYSTEM", PLAYER));
        assertThat(JournalEntry.of(finished("FAILURE"))).isEqualTo(new JournalEntry("attempt_failed", "SYSTEM", PLAYER));
        assertThat(JournalEntry.of(finished("ABORTED"))).isEqualTo(new JournalEntry("attempt_aborted", "SYSTEM", PLAYER));
    }

    @Test
    void walletAndScoreEvents() {
        assertThat(JournalEntry.of(new WalletChanged(SESSION, PLAYER, OTHER, 100, "START_BUDGET", 100, AT)))
                .isEqualTo(new JournalEntry("wallet_changed", "SYSTEM", PLAYER));
        assertThat(JournalEntry.of(new UpgradePurchased(SESSION, PLAYER, OTHER, "sensor.left", 20, AT)))
                .isEqualTo(new JournalEntry("upgrade_purchased", "PLAYER", PLAYER));
        assertThat(JournalEntry.of(new LeaderboardChanged(SESSION, 3, false, AT)))
                .isEqualTo(new JournalEntry("leaderboard_changed", "SYSTEM", null));
    }

    private static ModelVersionCreated model(String origin) {
        return new ModelVersionCreated(SESSION, PLAYER, OTHER, 2, origin, 1, AT);
    }

    private static AttemptFinished finished(String status) {
        return new AttemptFinished(SESSION, PLAYER, OTHER, 1, 1, status, new BigDecimal("71.500"), false, AT);
    }
}
