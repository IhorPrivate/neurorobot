package ua.nure.neurorobot.sessions.service;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.realtime.service.Audience;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;
import ua.nure.neurorobot.sessions.dto.PresentationCommandRequest;
import ua.nure.neurorobot.sessions.dto.PresentationDto;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.model.GameSession;
import ua.nure.neurorobot.sessions.repository.GameSessionRepository;

/**
 * Stores the presentation in the columns {@code presentation_*} of {@code game_sessions} under the row lock and announces
 * it to the screen. Never touches {@code state_version}, writes no control row and publishes no {@code DomainEvent}.
 */
@Service
public class DefaultSessionPresentationService implements SessionPresentationService {

    /** Realtime event type of events.md section 4. */
    public static final String EVENT_TYPE = "presentation.updated";

    private final GameSessionRepository sessions;
    private final RealtimePublisher realtime;

    /**
     * @param sessions session rows (locked {@code FOR UPDATE} by the command)
     * @param realtime sends {@code presentation.updated} after the commit
     */
    public DefaultSessionPresentationService(GameSessionRepository sessions, RealtimePublisher realtime) {
        this.sessions = sessions;
        this.realtime = realtime;
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public PresentationDto presentation(UUID sessionId) {
        GameSession s = sessions.findById(sessionId)
                .orElseThrow(() -> new ApiException(ProblemCode.SESSION_NOT_FOUND, "Session not found."));
        return toDto(s);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public PresentationDto ownedPresentation(UUID adminId, UUID sessionId) {
        GameSession s = sessions.findById(sessionId)
                .orElseThrow(() -> new ApiException(ProblemCode.SESSION_NOT_FOUND, "Session not found."));
        if (!s.getAdminId().equals(adminId)) {
            throw new ApiException(ProblemCode.FORBIDDEN, "The session belongs to another teacher.");
        }
        return toDto(s);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public PresentationOutcome setPresentation(UUID adminId, UUID sessionId, PresentationCommandRequest request) {
        GameSession s = sessions.findForUpdate(sessionId)
                .orElseThrow(() -> new ApiException(ProblemCode.SESSION_NOT_FOUND, "Session not found."));
        if (!s.getAdminId().equals(adminId)) {
            throw new ApiException(ProblemCode.FORBIDDEN, "The session belongs to another teacher.");
        }
        if (request.commandId().equals(s.getPresentationCommandId())) {
            if (Objects.equals(request.slideIndex(), s.getPresentationSlide())
                    && request.expectedStateVersion() == s.getPresentationVersion() - 1) {
                return new PresentationOutcome(toDto(s), true);
            }
            throw new ApiException(ProblemCode.COMMAND_ID_REUSED, "The command id was used for another command.");
        }
        if (request.expectedStateVersion() != s.getPresentationVersion()) {
            throw new ApiException(ProblemCode.STATE_VERSION_CONFLICT, "The presentation changed; reload it.",
                    s.getPresentationVersion());
        }
        if (s.getStatus() == SessionStatus.FINISHED || s.getStatus() == SessionStatus.CANCELLED) {
            throw new ApiException(ProblemCode.SESSION_FINISHED, "The session is over.");
        }
        s.setPresentationSlide(request.slideIndex());
        s.setPresentationVersion(s.getPresentationVersion() + 1);
        s.setPresentationCommandId(request.commandId());
        sessions.saveAndFlush(s);
        PresentationDto dto = toDto(s);
        realtime.publishAfterCommit(new RealtimeMessage(s.getId(), Set.of(Audience.SCREEN), null, EVENT_TYPE, dto));
        return new PresentationOutcome(dto, false);
    }

    /** The stored version, and the stored slide only while the session is LOBBY or ACTIVE (null otherwise). */
    private static PresentationDto toDto(GameSession s) {
        boolean live = s.getStatus() == SessionStatus.LOBBY || s.getStatus() == SessionStatus.ACTIVE;
        return new PresentationDto(live ? s.getPresentationSlide() : null, s.getPresentationVersion());
    }
}
