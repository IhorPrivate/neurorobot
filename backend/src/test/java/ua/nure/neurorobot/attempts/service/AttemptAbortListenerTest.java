package ua.nure.neurorobot.attempts.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.Order;
import ua.nure.neurorobot.attempts.dto.AttemptEndReason;
import ua.nure.neurorobot.attempts.dto.AttemptStatus;
import ua.nure.neurorobot.attempts.model.Attempt;
import ua.nure.neurorobot.attempts.repository.AttemptRepository;
import ua.nure.neurorobot.events.api.SessionCancelled;
import ua.nure.neurorobot.events.api.SessionFinished;
import ua.nure.neurorobot.events.api.StageUnlocked;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;

/** Row T24: which RUNNING attempts the three session events abort, and with which reason. */
class AttemptAbortListenerTest {

    private final ParticipantDirectory directory = mock(ParticipantDirectory.class);
    private final AttemptRepository attempts = mock(AttemptRepository.class);
    private final AttemptSettlement settlement = mock(AttemptSettlement.class);
    private final UUID sessionId = UUID.randomUUID();
    private final UUID adminId = UUID.randomUUID();
    private final UUID pupilOne = UUID.randomUUID();
    private final UUID pupilTwo = UUID.randomUUID();
    private final Attempt stageOne = AttemptTestData.attempt(UUID.randomUUID(), pupilOne, 1, 1);
    private final Attempt stageTwo = AttemptTestData.attempt(UUID.randomUUID(), pupilTwo, 2, 1);

    private AttemptAbortListener listener;

    @BeforeEach
    void wire() {
        listener = new AttemptAbortListener(directory, attempts, settlement);
        List<UUID> ids = List.of(pupilOne, pupilTwo);
        when(directory.idsBySession(sessionId)).thenReturn(ids);
        when(attempts.findByParticipantIdInAndStatus(ids, AttemptStatus.RUNNING)).thenReturn(List.of(stageOne, stageTwo));
    }

    @Test
    @DisplayName("T24 StageUnlocked aborts only the RUNNING attempts of the closed stage (STAGE_CLOSED); finish and cancel abort all (SESSION_FINISHED); all three run at order 10")
    void listeners_abortTheRightAttemptsWithTheRightReasonAtOrder10() throws Exception {
        // red when a listener has another order (the attempt would be aborted after training or participants ran)
        listener.onStageUnlocked(new StageUnlocked(sessionId, adminId, 6L, 1, 2, AttemptTestData.NOW));

        verify(settlement).abort(pupilOne, stageOne.getId(), sessionId, AttemptEndReason.STAGE_CLOSED);
        verify(settlement, never()).abort(pupilTwo, stageTwo.getId(), sessionId, AttemptEndReason.STAGE_CLOSED);

        listener.onFinished(new SessionFinished(sessionId, adminId, 7L, 2, AttemptTestData.NOW));

        verify(settlement).abort(pupilOne, stageOne.getId(), sessionId, AttemptEndReason.SESSION_FINISHED);
        verify(settlement).abort(pupilTwo, stageTwo.getId(), sessionId, AttemptEndReason.SESSION_FINISHED);

        org.mockito.Mockito.clearInvocations(settlement);
        listener.onCancelled(new SessionCancelled(sessionId, adminId, 8L, 2, AttemptTestData.NOW));

        verify(settlement).abort(pupilOne, stageOne.getId(), sessionId, AttemptEndReason.SESSION_FINISHED);
        verify(settlement).abort(pupilTwo, stageTwo.getId(), sessionId, AttemptEndReason.SESSION_FINISHED);

        assertThat(order("onStageUnlocked", StageUnlocked.class)).isEqualTo(10);
        assertThat(order("onFinished", SessionFinished.class)).isEqualTo(10);
        assertThat(order("onCancelled", SessionCancelled.class)).isEqualTo(10);
    }

    @Test
    @DisplayName("T62 a session without participants aborts nothing and reads no attempts")
    void listeners_whenTheSessionHasNoParticipants_doNothing() {
        // red when the empty id list is passed to the repository query (an empty IN list)
        UUID empty = UUID.randomUUID();
        when(directory.idsBySession(empty)).thenReturn(List.of());

        listener.onFinished(new SessionFinished(empty, adminId, 7L, 2, AttemptTestData.NOW));

        verifyNoInteractions(settlement);
        verify(attempts, never()).findByParticipantIdInAndStatus(any(), any());
    }

    private static int order(String method, Class<?> event) throws NoSuchMethodException {
        return AttemptAbortListener.class.getMethod(method, event).getAnnotation(Order.class).value();
    }
}
