package ua.nure.neurorobot.participants.service;

import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.participants.dto.ParticipantStatus;
import ua.nure.neurorobot.participants.dto.StageProgressDto;
import ua.nure.neurorobot.participants.model.Participant;
import ua.nure.neurorobot.participants.model.ParticipantState;
import ua.nure.neurorobot.participants.model.StageProgress;
import ua.nure.neurorobot.participants.model.StageProgressId;
import ua.nure.neurorobot.participants.repository.ParticipantRepository;
import ua.nure.neurorobot.participants.repository.ParticipantStateRepository;
import ua.nure.neurorobot.participants.repository.StageProgressRepository;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.dto.StageStatus;
import ua.nure.neurorobot.sessions.service.ParticipantActivity;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionState;
import ua.nure.neurorobot.sessions.service.SessionWorld;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.service.WorldConfigService;

/**
 * Version discipline of the participant head (architecture b.3). Lock order: session {@code FOR SHARE}, then the
 * {@code participant_state} row. The version grows once per transaction and participant ({@link #bumpOnce}); a read
 * inside a transaction that already bumped answers the version from before the increment.
 */
@Component
class StateHead {

    private static final Object BUMPED_KEY = new Object();

    private final SessionQuery sessions;
    private final ParticipantRepository participants;
    private final ParticipantStateRepository states;
    private final StageProgressRepository stageRows;
    private final WorldConfigService worlds;
    private final EntityManager entityManager;
    private final Clock clock;

    StateHead(SessionQuery sessions, ParticipantRepository participants, ParticipantStateRepository states,
              StageProgressRepository stageRows, WorldConfigService worlds, EntityManager entityManager, Clock clock) {
        this.sessions = sessions;
        this.participants = participants;
        this.states = states;
        this.stageRows = stageRows;
        this.worlds = worlds;
        this.entityManager = entityManager;
        this.clock = clock;
    }

    /**
     * The rows a command works on, locked.
     *
     * @param participant the participant entity
     * @param state       the locked {@code participant_state} entity
     * @param session     session state under the shared lock
     */
    record Locked(Participant participant, ParticipantState state, SessionState session) {
    }

    /**
     * Takes the locks in the fixed order: session {@code FOR SHARE}, then the participant state {@code FOR UPDATE}.
     *
     * @param participantId the participant
     * @return the locked rows
     * @throws ApiException PARTICIPANT_NOT_FOUND
     */
    Locked lock(UUID participantId) {
        Participant participant = participants.findById(participantId).orElseThrow(StateHead::notFound);
        SessionState session = sessions.lockForPlayerCommand(participant.getSessionId());
        ParticipantState state = states.lockById(participantId).orElseThrow(StateHead::notFound);
        if (!isBumped(participantId)) {
            entityManager.refresh(participant);
        }
        return new Locked(participant, state, session);
    }

    /**
     * Adds exactly one to the state version per transaction and participant and describes the state a handler sees.
     *
     * @param locked rows from {@link #lock}
     * @return context with {@code stateVersion = version before} and {@code nextStateVersion = version after}
     */
    PlayerContext bumpOnce(Locked locked) {
        ParticipantState state = locked.state();
        UUID participantId = state.getParticipantId();
        if (!isBumped(participantId)) {
            state.setStateVersion(state.getStateVersion() + 1);
            state.setUpdatedAt(clock.instant());
            markBumped(participantId);
        }
        return context(locked.participant(), state, locked.session(), state.getStateVersion() - 1, state.getStateVersion());
    }

    /**
     * Unlocked read of the state a handler would see. Inside a transaction that already bumped this participant both
     * versions are the version from before the increment.
     *
     * @param participantId the participant
     * @return the context
     * @throws ApiException PARTICIPANT_NOT_FOUND
     */
    PlayerContext read(UUID participantId) {
        Participant participant = participants.findById(participantId).orElseThrow(StateHead::notFound);
        ParticipantState state = states.findById(participantId).orElseThrow(StateHead::notFound);
        SessionState session = sessions.state(participant.getSessionId());
        long version = isBumped(participantId) ? state.getStateVersion() - 1 : state.getStateVersion();
        return context(participant, state, session, version, version);
    }

    /**
     * Changes the life-cycle status with a targeted update (never saves the entity, so presence writes committed in
     * between survive) and reloads the entity so that later reads in this transaction see the new status.
     *
     * @param participantId the participant
     * @param status        new status
     */
    void changeStatus(UUID participantId, ParticipantStatus status) {
        participants.updateStatus(participantId, status);
        participants.findById(participantId).ifPresent(entityManager::refresh);
    }

    /**
     * Attempt limit of a level.
     *
     * @param worldKey     world of the session
     * @param worldVersion world version of the session
     * @param stage        stage number
     * @return scored attempts allowed
     */
    int maxAttempts(String worldKey, String worldVersion, int stage) {
        return worlds.getStageDefinition(worldKey, worldVersion, stage).maxAttempts();
    }

    /**
     * The stage rows as DTOs.
     *
     * @param participantId the participant
     * @param sessionId     its session
     * @return one per level of the world
     */
    List<StageProgressDto> stages(UUID participantId, UUID sessionId) {
        SessionWorld world = sessions.world(sessionId);
        return stages(participantId, world.worldKey(), world.worldVersion());
    }

    /**
     * The stage rows as DTOs.
     *
     * @param participantId the participant
     * @param worldKey      world of the session
     * @param worldVersion  world version of the session
     * @return one per level of the world
     */
    List<StageProgressDto> stages(UUID participantId, String worldKey, String worldVersion) {
        List<StageProgressDto> result = new ArrayList<>();
        for (StageProgress row : stageRows.findByIdParticipantIdOrderByIdStageNo(participantId)) {
            result.add(ParticipantMapper.toDto(row, maxAttempts(worldKey, worldVersion, row.getId().getStageNo())));
        }
        return result;
    }

    private PlayerContext context(Participant participant, ParticipantState state, SessionState session,
                                  long stateVersion, long nextStateVersion) {
        SessionWorld world = sessions.world(participant.getSessionId());
        return new PlayerContext(participant.getId(), participant.getSessionId(), session,
                activity(state, world, session), world.worldKey(), world.worldVersion(), state.getCurrentModelId(),
                state.getWalletBalance(), stateVersion, nextStateVersion);
    }

    private ParticipantActivity activity(ParticipantState state, SessionWorld world, SessionState session) {
        int stage = state.getCurrentStage();
        boolean attemptRunning = state.getActiveAttemptId() != null;
        boolean trainingActive = state.getActiveTrainingJobId() != null;
        boolean hasModel = state.getCurrentModelId() != null;
        boolean over = session.status() == SessionStatus.FINISHED || session.status() == SessionStatus.CANCELLED;
        if (stage < 1 || stage > 2) { // SABOTAGE S12
            StageStatus status = stage == 0 ? StageStatus.LOCKED : StageStatus.CLOSED;
            return new ParticipantActivity(stage, status, 0, 0, attemptRunning, trainingActive, hasModel, false);
        }
        Optional<StageProgress> row = stageRows.findById(new StageProgressId(state.getParticipantId(), stage));
        LevelDefinition level = worlds.getStageDefinition(world.worldKey(), world.worldVersion(), stage);
        return new ParticipantActivity(stage, row.map(StageProgress::getStatus).orElse(StageStatus.LOCKED),
                row.map(StageProgress::getAttemptsUsed).orElse(0), level.maxAttempts(), attemptRunning, trainingActive,
                hasModel, !level.editableWeightSelectors().isEmpty());
    }

    private static boolean isBumped(UUID participantId) {
        Object bound = TransactionSynchronizationManager.getResource(BUMPED_KEY);
        return bound instanceof Set<?> ids && ids.contains(participantId);
    }

    @SuppressWarnings("unchecked")
    private static void markBumped(UUID participantId) {
        Object bound = TransactionSynchronizationManager.getResource(BUMPED_KEY);
        Set<UUID> ids;
        if (bound == null) {
            Set<UUID> created = new HashSet<>();
            ids = created;
            TransactionSynchronizationManager.bindResource(BUMPED_KEY, created);
            // Spring does not suspend foreign resources: a nested REQUIRES_NEW transaction must not see this set
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void suspend() {
                    TransactionSynchronizationManager.unbindResourceIfPossible(BUMPED_KEY);
                }

                @Override
                public void resume() {
                    TransactionSynchronizationManager.unbindResourceIfPossible(BUMPED_KEY);
                    TransactionSynchronizationManager.bindResource(BUMPED_KEY, created);
                }

                @Override
                public void afterCompletion(int status) {
                    TransactionSynchronizationManager.unbindResourceIfPossible(BUMPED_KEY);
                }
            });
        } else {
            ids = (Set<UUID>) bound;
        }
        ids.add(participantId);
    }

    private static ApiException notFound() {
        return new ApiException(ProblemCode.PARTICIPANT_NOT_FOUND, "The participant does not exist.");
    }
}
