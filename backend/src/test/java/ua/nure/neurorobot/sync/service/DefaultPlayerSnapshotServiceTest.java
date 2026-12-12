package ua.nure.neurorobot.sync.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.attempts.service.AttemptQuery;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.models.dto.ModelDto;
import ua.nure.neurorobot.models.service.ModelQuery;
import ua.nure.neurorobot.participants.dto.AvatarDto;
import ua.nure.neurorobot.participants.dto.ParticipantDto;
import ua.nure.neurorobot.participants.dto.ParticipantStatus;
import ua.nure.neurorobot.participants.dto.StageProgressDto;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.participants.service.PlayerContext;
import ua.nure.neurorobot.scores.dto.PlayerScoresDto;
import ua.nure.neurorobot.scores.service.ScoreQuery;
import ua.nure.neurorobot.sessions.dto.SessionSnapshot;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.dto.StageStatus;
import ua.nure.neurorobot.sessions.service.DenialReason;
import ua.nure.neurorobot.sessions.service.GuardResult;
import ua.nure.neurorobot.sessions.service.ParticipantActivity;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionState;
import ua.nure.neurorobot.sessions.service.SessionStateMachine;
import ua.nure.neurorobot.sync.dto.PermissionDto;
import ua.nure.neurorobot.sync.dto.PlayerPermissionsDto;
import ua.nure.neurorobot.sync.dto.PlayerSnapshot;
import ua.nure.neurorobot.training.service.TrainingQuery;
import ua.nure.neurorobot.wallet.service.WalletService;
import ua.nure.neurorobot.worlds.dto.WorldViewDto;
import ua.nure.neurorobot.worlds.service.WorldConfigService;

/** Rows U40 and U41: the player snapshot is composed from the read ports of the other modules. */
class DefaultPlayerSnapshotServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");

    private final UUID participantId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final ParticipantDirectory directory = mock(ParticipantDirectory.class);
    private final SessionQuery sessions = mock(SessionQuery.class);
    private final SessionStateMachine guards = mock(SessionStateMachine.class);
    private final WorldConfigService worlds = mock(WorldConfigService.class);
    private final ModelQuery models = mock(ModelQuery.class);
    private final AttemptQuery attempts = mock(AttemptQuery.class);
    private final TrainingQuery training = mock(TrainingQuery.class);
    private final ScoreQuery scores = mock(ScoreQuery.class);
    private final WalletService wallet = mock(WalletService.class);
    private final SessionSnapshot sessionSnapshot = mock(SessionSnapshot.class);
    private final ModelDto model = mock(ModelDto.class);
    private final PlayerScoresDto playerScores = mock(PlayerScoresDto.class);
    private final WorldViewDto worldView = mock(WorldViewDto.class);
    private final ParticipantDto participant = new ParticipantDto(participantId, "Robo", "Bolt", new AvatarDto("SKY", "ROUND", "NONE"),
            ParticipantStatus.PLAYING, true, NOW.minusSeconds(60), NOW);
    private final DefaultPlayerSnapshotService service = new DefaultPlayerSnapshotService(directory, sessions, guards, worlds,
            models, attempts, training, scores, wallet, Clock.fixed(NOW, ZoneOffset.UTC));
    private final List<StageProgressDto> stages = List.of(
            new StageProgressDto(1, StageStatus.CLOSED, 3, 3, NOW.minusSeconds(50), NOW.minusSeconds(40)),
            new StageProgressDto(2, StageStatus.OPEN, 1, 3, NOW.minusSeconds(30), null));
    private final SessionState sessionState = new SessionState(SessionStatus.ACTIVE, 2, false, 12L);

    @BeforeEach
    void wire() {
        when(directory.get(participantId)).thenReturn(participant);
        when(directory.stages(participantId)).thenReturn(stages);
        when(sessions.snapshot(sessionId)).thenReturn(sessionSnapshot);
        org.mockito.Mockito.doReturn(model).when(models).current(participantId);
        org.mockito.Mockito.doReturn(playerScores).when(scores).playerScores(participantId);
        when(worlds.worldView("robotics", "1.0.0")).thenReturn(worldView);
        when(wallet.ownedUpgradeKeys(participantId)).thenReturn(List.of("sensor-a"));
        when(attempts.active(participantId)).thenReturn(Optional.empty());
        when(training.active(participantId)).thenReturn(Optional.empty());
        when(training.lastFinished(participantId)).thenReturn(Optional.empty());
        when(guards.canEditArchitecture(any(), any())).thenReturn(GuardResult.allow());
        when(guards.canEditWeights(any(), any())).thenReturn(GuardResult.allow());
        when(guards.canTrain(any(), any())).thenReturn(GuardResult.allow());
        when(guards.canBuy(any(), any())).thenReturn(GuardResult.allow());
        when(guards.canStartAttempt(any(), any())).thenReturn(GuardResult.allow());
    }

    private void contextAtStage(int stage) {
        when(directory.context(participantId)).thenReturn(new PlayerContext(participantId, sessionId, sessionState,
                new ParticipantActivity(stage, StageStatus.OPEN, 1, 3, false, false, true, true), "robotics", "1.0.0",
                UUID.randomUUID(), 70, 5L, 5L));
    }

    @Test
    @DisplayName("U40 the snapshot takes version, stage, attempts of the current stage and the balance from the context, the rest from the ports")
    void u40_getPlayerSnapshot_composesFromThePorts() {
        // red when attemptsUsed is always taken from stage 1
        contextAtStage(2);

        PlayerSnapshot snapshot = service.getPlayerSnapshot(participantId);

        assertThat(snapshot.participantId()).isEqualTo(participantId);
        assertThat(snapshot.sessionId()).isEqualTo(sessionId);
        assertThat(snapshot.version()).isEqualTo(5L);
        assertThat(snapshot.stage()).isEqualTo(2);
        assertThat(snapshot.attemptsUsed()).isEqualTo(1);
        assertThat(snapshot.stages()).isEqualTo(stages);
        assertThat(snapshot.walletBalance()).isEqualTo(70);
        assertThat(snapshot.session()).isSameAs(sessionSnapshot);
        assertThat(snapshot.participant()).isSameAs(participant);
        assertThat(snapshot.currentModel()).isSameAs(model);
        assertThat(snapshot.scores()).isSameAs(playerScores);
        assertThat(snapshot.world()).isSameAs(worldView);
        assertThat(snapshot.ownedUpgradeKeys()).containsExactly("sensor-a");
        assertThat(snapshot.activeAttempt()).isNull();
        assertThat(snapshot.activeTraining()).isNull();
        assertThat(snapshot.lastTraining()).isNull();
        assertThat(snapshot.serverTime()).isEqualTo(NOW);
        assertThat(snapshot.permissions().canBuy().allowed()).isTrue();

        contextAtStage(1);
        assertThat(service.getPlayerSnapshot(participantId).attemptsUsed()).isEqualTo(3);
        contextAtStage(0);
        assertThat(service.getPlayerSnapshot(participantId).attemptsUsed()).isEqualTo(0);
        contextAtStage(3);
        assertThat(service.getPlayerSnapshot(participantId).attemptsUsed()).isEqualTo(0);
        when(directory.stages(participantId)).thenReturn(List.of(
                new StageProgressDto(null, StageStatus.LOCKED, 9, 3, null, null), stages.get(1)));
        contextAtStage(2);
        assertThat(service.getPlayerSnapshot(participantId).attemptsUsed()).isEqualTo(1);
        when(directory.stages(participantId)).thenReturn(stages);

        contextAtStage(2);
        when(scores.playerScores(participantId)).thenThrow(new UnsupportedOperationException("ScoreQuery is a stub"));
        assertThatThrownBy(() -> service.getPlayerSnapshot(participantId)).isInstanceOf(UnsupportedOperationException.class);
        org.mockito.Mockito.doReturn(playerScores).when(scores).playerScores(participantId);
        when(models.current(participantId)).thenThrow(new UnsupportedOperationException("ModelQuery is a stub"));
        assertThatThrownBy(() -> service.getPlayerSnapshot(participantId)).isInstanceOf(UnsupportedOperationException.class);
        org.mockito.Mockito.doReturn(model).when(models).current(participantId);
        when(sessions.snapshot(sessionId)).thenThrow(new UnsupportedOperationException("SessionQuery is a stub"));
        assertThatThrownBy(() -> service.getPlayerSnapshot(participantId)).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    @DisplayName("U41 each of the five guards maps to its own field; a deny reason becomes the ProblemCode of the same name; allow has no reason")
    void u41_permissions_mapEachGuardToItsField() {
        // red when canTrain and canBuy are swapped
        contextAtStage(2);
        when(guards.canEditArchitecture(any(), any())).thenReturn(GuardResult.deny(DenialReason.SESSION_PAUSED));
        when(guards.canEditWeights(any(), any())).thenReturn(GuardResult.deny(DenialReason.WEIGHT_NOT_EDITABLE));
        when(guards.canTrain(any(), any())).thenReturn(GuardResult.deny(DenialReason.TRAINING_ACTIVE));
        when(guards.canBuy(any(), any())).thenReturn(GuardResult.allow());
        when(guards.canStartAttempt(any(), any())).thenReturn(GuardResult.deny(DenialReason.ATTEMPT_LIMIT_REACHED));

        PlayerPermissionsDto permissions = service.getPlayerSnapshot(participantId).permissions();

        assertThat(permissions.canEditArchitecture()).isEqualTo(new PermissionDto(false, ProblemCode.SESSION_PAUSED));
        assertThat(permissions.canEditWeights()).isEqualTo(new PermissionDto(false, ProblemCode.WEIGHT_NOT_EDITABLE));
        assertThat(permissions.canTrain()).isEqualTo(new PermissionDto(false, ProblemCode.TRAINING_ACTIVE));
        assertThat(permissions.canBuy()).isEqualTo(new PermissionDto(true, null));
        assertThat(permissions.canStartAttempt()).isEqualTo(new PermissionDto(false, ProblemCode.ATTEMPT_LIMIT_REACHED));

        for (DenialReason reason : DenialReason.values()) {
            when(guards.canBuy(any(), any())).thenReturn(GuardResult.deny(reason));
            PermissionDto buy = service.getPlayerSnapshot(participantId).permissions().canBuy();
            assertThat(buy.allowed()).isFalse();
            assertThat(buy.reason()).isEqualTo(ProblemCode.valueOf(reason.name()));
        }
    }
}
