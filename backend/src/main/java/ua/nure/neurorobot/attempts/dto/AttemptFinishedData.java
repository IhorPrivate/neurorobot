package ua.nure.neurorobot.attempts.dto;

import java.util.List;
import java.util.UUID;
import ua.nure.neurorobot.participants.dto.StageProgressDto;
import ua.nure.neurorobot.scores.dto.PlayerScoresDto;

/**
 * Payload of the realtime event {@code attempt.finished} (events.md section 4).
 *
 * @param participantId owner of the attempt
 * @param stateVersion  participant state version after the attempt was settled
 * @param attempt       the settled attempt
 * @param newBest       true when this attempt became the participant's best of its stage
 * @param coinsEarned   currency granted for this attempt (equals {@code attempt.coinsEarned})
 * @param walletBalance balance after the grant
 * @param stages        the stage rows of the participant, one per level
 * @param scores        the participant's own scores after the attempt; {@code finalStanding} is null here
 */
public record AttemptFinishedData(
        UUID participantId,
        long stateVersion,
        AttemptDto attempt,
        boolean newBest,
        int coinsEarned,
        int walletBalance,
        List<StageProgressDto> stages,
        PlayerScoresDto scores) {
}
