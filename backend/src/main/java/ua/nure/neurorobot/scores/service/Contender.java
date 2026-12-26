package ua.nure.neurorobot.scores.service;

import java.util.List;
import java.util.UUID;

/**
 * One pupil as the ranking sees them.
 *
 * @param participantId id of the pupil
 * @param joinOrder     position in join order; orders pupils inside a shared place
 * @param bests         at most one best per stage; checked by {@link LeaderboardRanking}
 * @param levelsRun     levels the session ran, L: the divisor of the means
 */
record Contender(UUID participantId, int joinOrder, List<StageBest> bests, int levelsRun) {
}
