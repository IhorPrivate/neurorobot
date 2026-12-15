package ua.nure.neurorobot.scores.service;

import java.util.UUID;
import ua.nure.neurorobot.scores.dto.LeaderboardView;

/** Rating bookkeeping (best_stage_scores) and the three tables. */
public interface ScoreService {

    /**
     * Compares a settled attempt with the participant's best of the stage (order: combined, quality, fewer
     * ticks, earlier attempt), stores it when better, and schedules a leaderboard publication.
     */
    BestScoreUpdate updateBest(SettledAttempt attempt);

    /** Live leaderboard of a session, or the frozen one after the finish. */
    LeaderboardView sessionLeaderboard(UUID sessionId);

    /** Builds, stores and publishes the final leaderboard. Called by the listener of SessionFinished. */
    LeaderboardView freezeFinal(UUID sessionId);
}
