package ua.nure.neurorobot.attempts.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.scores.dto.PlayerScoresDto;
import ua.nure.neurorobot.scores.dto.StageScoreDto;
import ua.nure.neurorobot.scores.service.BestScoreUpdate;
import ua.nure.neurorobot.scores.service.ScoreQuery;
import ua.nure.neurorobot.scores.service.ScoreService;
import ua.nure.neurorobot.scores.service.SettledAttempt;

/** Row T27 (was T25): the seam to the module scores delegates, and a failure of scores is never swallowed. */
class ScoreHandOverTest {

    private final ScoreService scoreService = mock(ScoreService.class);
    private final ScoreQuery scoreQuery = mock(ScoreQuery.class);
    private final ScoreHandOver handOver = new ScoreHandOver(scoreService, scoreQuery);
    private final UUID participantId = UUID.randomUUID();

    private SettledAttempt settled() {
        return new SettledAttempt(UUID.randomUUID(), participantId, UUID.randomUUID(), 1, 1, true, new BigDecimal("100.000"),
                new BigDecimal("100.000"), new BigDecimal("100.000"), 9, AttemptTestData.NOW);
    }

    @Test
    @DisplayName("T27 the hand-over delegates to scores; an UnsupportedOperationException or an IllegalStateException of scores propagates")
    void handOver_delegates_andNeverSwallowsAFailureOfScores() {
        // red when the catch of UnsupportedOperationException or of RuntimeException is restored (the failure becomes a fallback)
        BestScoreUpdate real = new BestScoreUpdate(false, true, true);
        PlayerScoresDto realScores = new PlayerScoresDto(List.of(), new BigDecimal("42.000"), null);
        UUID bestId = UUID.randomUUID();
        SettledAttempt attempt = settled();
        doReturn(real).when(scoreService).updateBest(attempt);
        doReturn(realScores).when(scoreQuery).playerScores(participantId);
        doReturn(List.of(new StageScoreDto(1, bestId, 2, new BigDecimal("90.000"), new BigDecimal("90.000"),
                new BigDecimal("90.000"), 9))).when(scoreQuery).stageScores(participantId);

        assertThat(handOver.updateBest(attempt)).isSameAs(real);
        assertThat(handOver.playerScores(participantId)).isSameAs(realScores);
        assertThat(handOver.bestAttemptIds(participantId)).containsExactly(bestId);

        doThrow(new UnsupportedOperationException("not implemented")).when(scoreService).updateBest(any());
        doThrow(new UnsupportedOperationException("not implemented")).when(scoreQuery).playerScores(participantId);
        assertThatThrownBy(() -> handOver.updateBest(settled())).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> handOver.playerScores(participantId)).isInstanceOf(UnsupportedOperationException.class);

        doThrow(new IllegalStateException("broken")).when(scoreService).updateBest(any());
        doThrow(new IllegalStateException("broken")).when(scoreQuery).playerScores(participantId);
        assertThatThrownBy(() -> handOver.updateBest(settled())).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> handOver.playerScores(participantId)).isInstanceOf(IllegalStateException.class);
    }
}
