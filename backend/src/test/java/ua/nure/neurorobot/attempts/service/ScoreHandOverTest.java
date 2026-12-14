package ua.nure.neurorobot.attempts.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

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

/** Row T25: settlement goes on while the module scores is a stub, and only then. */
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
    @DisplayName("T25 a stub (UnsupportedOperationException) gives the fallback best, empty scores and no best ids; real answers pass; other failures propagate")
    void handOver_whenScoresIsAStub_fallsBackAndOtherwisePassesThrough() {
        // red when RuntimeException is caught instead of UnsupportedOperationException (the IllegalStateException is swallowed)
        when(scoreService.updateBest(any())).thenThrow(new UnsupportedOperationException("skeleton"));
        when(scoreQuery.playerScores(participantId)).thenThrow(new UnsupportedOperationException("skeleton"));
        when(scoreQuery.stageScores(participantId)).thenReturn(List.of());

        assertThat(handOver.updateBest(settled(), true)).isEqualTo(new BestScoreUpdate(true, false, false));
        assertThat(handOver.updateBest(settled(), false)).isEqualTo(new BestScoreUpdate(false, false, false));
        PlayerScoresDto scores = handOver.playerScores(participantId);
        assertThat(scores.stages()).isEmpty();
        assertThat(scores.overallScore()).isEqualByComparingTo("0.000");
        assertThat(scores.overallScore().scale()).isEqualTo(3);
        assertThat(scores.finalStanding()).isNull();
        assertThat(handOver.bestAttemptIds(participantId)).isEmpty();

        BestScoreUpdate real = new BestScoreUpdate(false, true, true);
        PlayerScoresDto realScores = new PlayerScoresDto(List.of(), new BigDecimal("42.000"), null);
        UUID bestId = UUID.randomUUID();
        doReturn(real).when(scoreService).updateBest(any());
        doReturn(realScores).when(scoreQuery).playerScores(participantId);
        doReturn(List.of(new StageScoreDto(1, bestId, 2, new BigDecimal("90.000"), new BigDecimal("90.000"),
                new BigDecimal("90.000"), 9))).when(scoreQuery).stageScores(participantId);
        assertThat(handOver.updateBest(settled(), true)).isSameAs(real);
        assertThat(handOver.playerScores(participantId)).isSameAs(realScores);
        assertThat(handOver.bestAttemptIds(participantId)).containsExactly(bestId);

        doThrow(new IllegalStateException("broken")).when(scoreService).updateBest(any());
        doThrow(new IllegalStateException("broken")).when(scoreQuery).playerScores(participantId);
        assertThatThrownBy(() -> handOver.updateBest(settled(), true)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> handOver.playerScores(participantId)).isInstanceOf(IllegalStateException.class);
    }
}
