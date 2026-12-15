package ua.nure.neurorobot.events.service;

import java.util.UUID;
import ua.nure.neurorobot.events.api.AttemptFinished;
import ua.nure.neurorobot.events.api.AttemptStarted;
import ua.nure.neurorobot.events.api.DomainEvent;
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

/**
 * How a domain event is written to the journal: the table of architecture section c.6.
 *
 * @param eventType     value of {@code game_events.event_type}
 * @param actor         {@code PLAYER}, {@code ADMIN} or {@code SYSTEM}
 * @param participantId the participant the event is about, or null
 */
public record JournalEntry(String eventType, String actor, UUID participantId) {

    /** Actor value of a participant. */
    public static final String PLAYER = "PLAYER";

    /** Actor value of the teacher. */
    public static final String ADMIN = "ADMIN";

    /** Actor value of the server. */
    public static final String SYSTEM = "SYSTEM";

    /**
     * Journal type, actor and participant of an event. The switch has no default branch: a new event record
     * must get its row here before the code compiles.
     *
     * @param event the event
     * @return its journal entry
     */
    public static JournalEntry of(DomainEvent event) {
        return switch (event) {
            case SessionCreated e -> new JournalEntry("session_created", ADMIN, null);
            case SessionStarted e -> new JournalEntry("session_started", ADMIN, null);
            case SessionPaused e -> new JournalEntry("session_paused", ADMIN, null);
            case SessionResumed e -> new JournalEntry("session_resumed", ADMIN, null);
            case StageUnlocked e -> new JournalEntry("stage" + e.closedStage() + "_completed", ADMIN, null);
            case SessionFinished e -> new JournalEntry("session_finished", ADMIN, null);
            case SessionCancelled e -> new JournalEntry("session_cancelled", e.adminId() == null ? SYSTEM : ADMIN, null);
            case ParticipantJoined e -> new JournalEntry("participant_joined", PLAYER, e.participantId());
            case ParticipantRecovered e -> new JournalEntry("participant_reconnected", PLAYER, e.participantId());
            case ParticipantConnectionChanged e ->
                    new JournalEntry(e.connected() ? "participant_online" : "participant_offline", SYSTEM, e.participantId());
            case ModelVersionCreated e -> new JournalEntry(modelType(e.origin()), modelActor(e.origin()), e.participantId());
            case TrainingStarted e -> new JournalEntry("training_started", PLAYER, e.participantId());
            case TrainingFinished e -> new JournalEntry("training_completed", SYSTEM, e.participantId());
            case AttemptStarted e -> new JournalEntry("attempt_started", PLAYER, e.participantId());
            case AttemptFinished e -> new JournalEntry(attemptType(e.status()), SYSTEM, e.participantId());
            case WalletChanged e -> new JournalEntry("wallet_changed", SYSTEM, e.participantId());
            case UpgradePurchased e -> new JournalEntry("upgrade_purchased", PLAYER, e.participantId());
            case LeaderboardChanged e -> new JournalEntry("leaderboard_changed", SYSTEM, null);
        };
    }

    private static String modelType(String origin) {
        if ("ARCHITECTURE".equals(origin)) {
            return "architecture_changed";
        }
        if ("MANUAL_WEIGHTS".equals(origin)) {
            return "weight_changed";
        }
        return "model_created";
    }

    private static String modelActor(String origin) {
        return "INITIAL".equals(origin) || "TRAINED".equals(origin) ? SYSTEM : PLAYER;
    }

    private static String attemptType(String status) {
        if ("SUCCESS".equals(status)) {
            return "attempt_finished";
        }
        if ("FAILURE".equals(status)) {
            return "attempt_failed";
        }
        return "attempt_aborted";
    }
}
