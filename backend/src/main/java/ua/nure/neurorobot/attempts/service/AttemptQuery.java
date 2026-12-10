package ua.nure.neurorobot.attempts.service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import ua.nure.neurorobot.attempts.dto.ActiveAttemptDto;
import ua.nure.neurorobot.attempts.dto.AttemptDto;

/** Read access to attempts for {@code sync}. */
public interface AttemptQuery {

    /** The RUNNING attempt with its last confirmed state. */
    Optional<ActiveAttemptDto> active(UUID participantId);

    /** Attempts of a participant ordered by stage and attempt number; {@code stage} null for all. */
    List<AttemptDto> list(UUID participantId, Integer stage);

    /** Totals of a session. */
    AttemptTotals totals(UUID sessionId);
}
