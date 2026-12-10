package ua.nure.neurorobot.attempts.service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.attempts.dto.ActiveAttemptDto;
import ua.nure.neurorobot.attempts.dto.AttemptDto;

/**
 * Skeleton stand-in for {@link AttemptQuery} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/10-attempts} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubAttemptQuery implements AttemptQuery {

    @Override
    public Optional<ActiveAttemptDto> active(UUID participantId) {
        return Optional.empty();
    }

    @Override
    public List<AttemptDto> list(UUID participantId, Integer stage) {
        return List.of();
    }

    @Override
    public AttemptTotals totals(UUID sessionId) {
        throw new UnsupportedOperationException("AttemptQuery.totals is not implemented yet (feature/10-attempts)");
    }
}
