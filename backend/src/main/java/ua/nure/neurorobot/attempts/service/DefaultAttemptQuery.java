package ua.nure.neurorobot.attempts.service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.attempts.dto.ActiveAttemptDto;
import ua.nure.neurorobot.attempts.dto.AttemptDto;

/** {@link AttemptQuery} over the {@link AttemptReader}. */
@Service
public class DefaultAttemptQuery implements AttemptQuery {

    private final AttemptReader reader;

    DefaultAttemptQuery(AttemptReader reader) {
        this.reader = reader;
    }

    @Override
    public Optional<ActiveAttemptDto> active(UUID participantId) {
        return reader.active(participantId);
    }

    @Override
    public List<AttemptDto> list(UUID participantId, Integer stage) {
        return reader.list(participantId, stage);
    }

    @Override
    public AttemptTotals totals(UUID sessionId) {
        return reader.totals(sessionId);
    }
}
