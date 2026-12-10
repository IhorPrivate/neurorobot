package ua.nure.neurorobot.events.api;

import java.time.Instant;
import java.util.UUID;

/** A new leaderboard version exists; {@code finalTable} is true for the frozen final table. */
public record LeaderboardChanged(UUID sessionId, long leaderboardVersion, boolean finalTable, Instant occurredAt) implements ScoreEvent {}
