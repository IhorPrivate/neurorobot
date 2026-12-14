package ua.nure.neurorobot.attempts.service;

import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import ua.nure.neurorobot.attempts.dto.AttemptFinishedData;
import ua.nure.neurorobot.attempts.dto.AttemptStepData;
import ua.nure.neurorobot.attempts.dto.AttemptStepDto;
import ua.nure.neurorobot.attempts.model.Attempt;
import ua.nure.neurorobot.realtime.service.Audience;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;

/**
 * Sends {@code attempt.step} and {@code attempt.finished} to the pupil and to the teacher. Every message goes out after
 * commit and is never coalesced: a client reads the gap-free step numbers.
 */
@Component
class AttemptAnnouncer {

    static final String STEP_TYPE = "attempt.step";
    static final String FINISHED_TYPE = "attempt.finished";
    private static final Set<Audience> AUDIENCES = Set.of(Audience.PLAYER, Audience.ADMIN);

    private final RealtimePublisher realtime;

    AttemptAnnouncer(RealtimePublisher realtime) {
        this.realtime = realtime;
    }

    /** Announces one recorded tick. */
    void step(UUID sessionId, Attempt attempt, AttemptStepDto step) {
        realtime.publishAfterCommit(new RealtimeMessage(sessionId, AUDIENCES, attempt.getParticipantId(), STEP_TYPE,
                new AttemptStepData(attempt.getParticipantId(), attempt.getId(), attempt.getStageNo(),
                        attempt.getAttemptNo(), step)));
    }

    /** Announces the end of an attempt (SUCCESS, FAILURE or ABORTED). */
    void finished(UUID sessionId, AttemptFinishedData data) {
        realtime.publishAfterCommit(new RealtimeMessage(sessionId, AUDIENCES, data.participantId(), FINISHED_TYPE, data));
    }
}
