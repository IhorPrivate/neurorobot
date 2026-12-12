package ua.nure.neurorobot.sync.service;

import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.nure.neurorobot.attempts.service.AttemptQuery;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.models.service.ModelQuery;
import ua.nure.neurorobot.participants.dto.StageProgressDto;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.participants.service.PlayerContext;
import ua.nure.neurorobot.scores.service.ScoreQuery;
import ua.nure.neurorobot.sessions.service.GuardResult;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionStateMachine;
import ua.nure.neurorobot.sync.dto.PermissionDto;
import ua.nure.neurorobot.sync.dto.PlayerPermissionsDto;
import ua.nure.neurorobot.sync.dto.PlayerSnapshot;
import ua.nure.neurorobot.training.service.TrainingQuery;
import ua.nure.neurorobot.wallet.service.WalletService;
import ua.nure.neurorobot.worlds.service.WorldConfigService;

/**
 * Real {@link PlayerSnapshotService}: composes the snapshot from the read ports of the other modules. A port that is
 * still a skeleton stub throws {@link UnsupportedOperationException}, which REST answers as 501.
 */
@Service
public class DefaultPlayerSnapshotService implements PlayerSnapshotService {

    private final ParticipantDirectory directory;
    private final SessionQuery sessions;
    private final SessionStateMachine guards;
    private final WorldConfigService worlds;
    private final ModelQuery models;
    private final AttemptQuery attempts;
    private final TrainingQuery training;
    private final ScoreQuery scores;
    private final WalletService wallet;
    private final Clock clock;

    /**
     * @param directory participants
     * @param sessions  session snapshots
     * @param guards    session state machine guards
     * @param worlds    world configuration
     * @param models    current model
     * @param attempts  active attempt
     * @param training  training jobs
     * @param scores    player scores
     * @param wallet    wallet (owned upgrades)
     * @param clock     application clock
     */
    public DefaultPlayerSnapshotService(ParticipantDirectory directory, SessionQuery sessions, SessionStateMachine guards,
            WorldConfigService worlds, ModelQuery models, AttemptQuery attempts, TrainingQuery training, ScoreQuery scores,
            WalletService wallet, Clock clock) {
        this.directory = directory;
        this.sessions = sessions;
        this.guards = guards;
        this.worlds = worlds;
        this.models = models;
        this.attempts = attempts;
        this.training = training;
        this.scores = scores;
        this.wallet = wallet;
        this.clock = clock;
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public PlayerSnapshot getPlayerSnapshot(UUID participantId) {
        PlayerContext ctx = directory.context(participantId);
        int stage = ctx.activity().stage();
        List<StageProgressDto> stages = directory.stages(participantId);
        int attemptsUsed = stages.stream()
                .filter(s -> s.stageNo() != null && s.stageNo() == stage)
                .map(StageProgressDto::attemptsUsed)
                .findFirst()
                .orElse(0);
        return new PlayerSnapshot(
                participantId,
                ctx.sessionId(),
                ctx.stateVersion(),
                sessions.snapshot(ctx.sessionId()),
                directory.get(participantId),
                stage,
                attemptsUsed,
                stages,
                ctx.walletBalance(),
                models.current(participantId),
                attempts.active(participantId).orElse(null),
                training.active(participantId).orElse(null),
                training.lastFinished(participantId).orElse(null),
                wallet.ownedUpgradeKeys(participantId),
                scores.playerScores(participantId),
                permissions(ctx),
                worlds.worldView(ctx.worldKey(), ctx.worldVersion()),
                clock.instant());
    }

    private PlayerPermissionsDto permissions(PlayerContext ctx) {
        return new PlayerPermissionsDto(
                permission(guards.canEditArchitecture(ctx.session(), ctx.activity())),
                permission(guards.canEditWeights(ctx.session(), ctx.activity())),
                permission(guards.canTrain(ctx.session(), ctx.activity())),
                permission(guards.canBuy(ctx.session(), ctx.activity())),
                permission(guards.canStartAttempt(ctx.session(), ctx.activity())));
    }

    private static PermissionDto permission(GuardResult result) {
        return new PermissionDto(result.allowed(), result.allowed() ? null : ProblemCode.valueOf(result.reason().name()));
    }
}
