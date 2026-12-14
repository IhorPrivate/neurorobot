package ua.nure.neurorobot.scores.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import ua.nure.neurorobot.auth.service.NrPrincipal;
import ua.nure.neurorobot.auth.service.ScreenPrincipal;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.scores.dto.LeaderboardView;
import ua.nure.neurorobot.sessions.service.SessionViewerAccess;

/** Row T26: the permission check of the leaderboard route comes before any read. */
class ScreenLeaderboardServiceTest {

    private final SessionViewerAccess access = mock(SessionViewerAccess.class);
    private final ScoreService scores = mock(ScoreService.class);
    private final ScreenLeaderboardService service = new ScreenLeaderboardService(access, scores);
    private final UUID sessionId = UUID.randomUUID();
    private final NrPrincipal caller = new ScreenPrincipal(sessionId);

    @Test
    @DisplayName("T26 getLeaderboard calls requireViewer before it reads; FORBIDDEN propagates and nothing is read")
    void getLeaderboard_checksTheViewerFirst() {
        // red when requireViewer is called after the read (the denied caller would trigger a read of another session)
        LeaderboardView view = ScoresTestData.view(sessionId, 3, false, 1, List.of(), List.of(), List.of());
        when(scores.sessionLeaderboard(sessionId)).thenReturn(view);

        assertThat(service.getLeaderboard(caller, sessionId)).isSameAs(view);

        InOrder order = inOrder(access, scores);
        order.verify(access).requireViewer(caller, sessionId);
        order.verify(scores).sessionLeaderboard(sessionId);

        UUID foreign = UUID.randomUUID();
        doThrow(new ApiException(ProblemCode.FORBIDDEN, "Not your session.")).when(access).requireViewer(caller, foreign);

        assertThatThrownBy(() -> service.getLeaderboard(caller, foreign)).isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).code()).isEqualTo(ProblemCode.FORBIDDEN);
        verify(scores, never()).sessionLeaderboard(foreign);
    }
}
