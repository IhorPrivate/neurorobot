package ua.nure.neurorobot.scores.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.nure.neurorobot.auth.service.NrPrincipal;
import ua.nure.neurorobot.scores.dto.LeaderboardView;
import ua.nure.neurorobot.sessions.service.SessionViewerAccess;

/** The route service of the public leaderboard: checks who looks, then reads. */
@Service
public class ScreenLeaderboardService {

    private final SessionViewerAccess access;
    private final ScoreService scores;

    /**
     * @param access viewer check of the sessions module
     * @param scores score service
     */
    public ScreenLeaderboardService(SessionViewerAccess access, ScoreService scores) {
        this.access = access;
        this.scores = scores;
    }

    /**
     * @param caller    the authenticated caller
     * @param sessionId session
     * @return live or frozen leaderboard
     * @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND or FORBIDDEN
     */
    @Transactional(readOnly = true)
    public LeaderboardView getLeaderboard(NrPrincipal caller, UUID sessionId) {
        access.requireViewer(caller, sessionId);
        return scores.sessionLeaderboard(sessionId);
    }
}
