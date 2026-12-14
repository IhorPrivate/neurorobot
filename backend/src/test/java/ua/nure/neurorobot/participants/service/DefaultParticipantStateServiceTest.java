package ua.nure.neurorobot.participants.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.participants.dto.ParticipantStatus;
import ua.nure.neurorobot.participants.model.StageProgress;
import ua.nure.neurorobot.participants.repository.CommandReceiptRepository;
import ua.nure.neurorobot.participants.service.ParticipantStatusPublisher.StatusChange;
import ua.nure.neurorobot.sessions.dto.StageStatus;

/** Rows U07 to U10: the mutable head of a participant over a real {@link StateHead} on mocked repositories. */
class DefaultParticipantStateServiceTest {

    private final HeadFixture fx = new HeadFixture();
    private final ParticipantStatusPublisher publisher = mock(ParticipantStatusPublisher.class);
    private final DefaultParticipantStateService service = new DefaultParticipantStateService(fx.head, fx.participants,
            fx.states, fx.stageRows, fx.sessions, publisher, fx.clock);

    @BeforeEach
    void begin() {
        fx.begin();
    }

    @AfterEach
    void end() {
        fx.end();
    }

    @Test
    @DisplayName("U07 mutate twice, and execute then mutate, in one transaction add one in total; setters change only their field")
    void u07_mutate_bumpsOncePerTransaction_settersNeverBump() {
        // red when the version is incremented on every call instead of once per transaction and participant
        AtomicReference<PlayerContext> first = new AtomicReference<>();
        AtomicReference<PlayerContext> second = new AtomicReference<>();

        String answer = service.mutate(fx.participantId, context -> {
            first.set(context);
            return "one";
        });
        service.mutate(fx.participantId, context -> {
            second.set(context);
            return "two";
        });

        assertThat(answer).isEqualTo("one");
        assertThat(fx.state.getStateVersion()).isEqualTo(6L);
        assertThat(first.get().stateVersion()).isEqualTo(5L);
        assertThat(first.get().nextStateVersion()).isEqualTo(6L);
        assertThat(second.get().stateVersion()).isEqualTo(5L);
        assertThat(second.get().nextStateVersion()).isEqualTo(6L);

        fx.restart();
        DefaultPlayerCommandExecutor executor = new DefaultPlayerCommandExecutor(fx.head, mock(CommandReceiptRepository.class),
                JsonMapper.builder().build(), fx.clock);
        executor.execute(new PlayerCommand(fx.participantId, UUID.randomUUID(), 6L, "SET_READY", "request", 200), String.class,
                context -> "x");
        service.mutate(fx.participantId, context -> null);

        assertThat(fx.state.getStateVersion()).isEqualTo(7L);

        UUID model = UUID.randomUUID();
        UUID attempt = UUID.randomUUID();
        UUID job = UUID.randomUUID();
        service.setCurrentModel(fx.participantId, model);
        assertThat(fx.state.getCurrentModelId()).isEqualTo(model);
        assertThat(fx.state.getActiveAttemptId()).isNull();
        assertThat(fx.state.getActiveTrainingJobId()).isNull();
        service.setActiveAttempt(fx.participantId, attempt);
        assertThat(fx.state.getActiveAttemptId()).isEqualTo(attempt);
        assertThat(fx.state.getActiveTrainingJobId()).isNull();
        assertThat(fx.state.getCurrentModelId()).isEqualTo(model);
        service.setActiveAttempt(fx.participantId, null);
        service.setActiveTraining(fx.participantId, job);
        assertThat(fx.state.getActiveTrainingJobId()).isEqualTo(job);
        assertThat(fx.state.getActiveAttemptId()).isNull();
        assertThat(fx.state.getWalletBalance()).isEqualTo(50);
        assertThat(fx.state.getStateVersion()).isEqualTo(7L);
    }

    @Test
    @DisplayName("U08 adjustBalance returns the new balance; a result below zero is INSUFFICIENT_BALANCE and changes nothing")
    void u08_adjustBalance_returnsBalance_refusesNegative() {
        // red when a negative balance is allowed
        assertThat(service.adjustBalance(fx.participantId, 30)).isEqualTo(80);
        assertThat(service.adjustBalance(fx.participantId, -80)).isEqualTo(0);

        assertThatThrownBy(() -> service.adjustBalance(fx.participantId, -1))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.INSUFFICIENT_BALANCE));

        assertThat(fx.state.getWalletBalance()).isEqualTo(0);
        assertThat(fx.state.getStateVersion()).isEqualTo(5L);
    }

    @Test
    @DisplayName("U09 registerAttemptStart answers 1, 2, 3 and refuses the next one with ATTEMPT_LIMIT_REACHED")
    void u09_registerAttemptStart_countsUpToTheLimit() {
        // red when the limit check uses > instead of >=: a fourth attempt is counted
        StageProgress row = fx.stageRow(1, StageStatus.OPEN, 0);

        assertThat(service.registerAttemptStart(fx.participantId, 1)).isEqualTo(1);
        assertThat(service.registerAttemptStart(fx.participantId, 1)).isEqualTo(2);
        assertThat(service.registerAttemptStart(fx.participantId, 1)).isEqualTo(3);

        assertThatThrownBy(() -> service.registerAttemptStart(fx.participantId, 1))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.ATTEMPT_LIMIT_REACHED));
        assertThat(row.getAttemptsUsed()).isEqualTo(3);
        assertThat(row.getVersion()).isEqualTo(3L);
    }

    @Test
    @DisplayName("U10 markStageWaiting turns an OPEN stage and the participant WAITING and publishes it; another stage status is STAGE_NOT_OPEN")
    void u10_markStageWaiting_opensToWaiting() {
        // red when the participant status is left unchanged (no status write, no participant.status event)
        StageProgress open = fx.stageRow(1, StageStatus.OPEN, 1);
        fx.stageRow(2, StageStatus.LOCKED, 0);

        service.markStageWaiting(fx.participantId, 1);

        assertThat(open.getStatus()).isEqualTo(StageStatus.WAITING);
        assertThat(open.getVersion()).isEqualTo(1L);
        verify(fx.participants).updateStatus(fx.participantId, ParticipantStatus.WAITING);
        verify(publisher).publish(fx.participantId, StatusChange.WAITING);

        assertThatThrownBy(() -> service.markStageWaiting(fx.participantId, 2))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.STAGE_NOT_OPEN));
        assertThatThrownBy(() -> service.markStageWaiting(fx.participantId, 1))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.STAGE_NOT_OPEN));
        verify(publisher).publish(any(), any());
        verify(fx.participants, times(1)).updateStatus(any(), any());
    }
}
