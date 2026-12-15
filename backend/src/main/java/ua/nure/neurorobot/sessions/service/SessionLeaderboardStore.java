package ua.nure.neurorobot.sessions.service;

import java.util.Optional;
import java.util.UUID;

/** Storage of leaderboard facts that live in game_sessions; used by {@code scores} only. */
public interface SessionLeaderboardStore {

    /**
     * Current {@code leaderboard_version}.
     *
     * @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND
     */
    long leaderboardVersion(UUID sessionId);

    /** Increments and returns {@code leaderboard_version}. */
    long nextLeaderboardVersion(UUID sessionId);

    /** Stores the frozen final table (JSON of LeaderboardView). Allowed once, only when FINISHED. */
    void storeFinalLeaderboard(UUID sessionId, String leaderboardJson);

    /** The frozen final table, when the session is FINISHED. */
    Optional<String> finalLeaderboard(UUID sessionId);
}
