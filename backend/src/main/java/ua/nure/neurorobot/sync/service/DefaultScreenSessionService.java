package ua.nure.neurorobot.sync.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.nure.neurorobot.auth.service.NrPrincipal;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.sessions.dto.SessionSnapshot;
import ua.nure.neurorobot.sessions.service.SessionPresentationService;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionViewerAccess;
import ua.nure.neurorobot.sync.dto.ScreenSessionResponse;
import ua.nure.neurorobot.worlds.service.WorldConfigService;

/** Projector view of a session: state, join URL, world title, head count, presentation. */
@Service
public class DefaultScreenSessionService implements ScreenSessionService {

    private final SessionQuery sessions;
    private final SessionViewerAccess viewers;
    private final WorldConfigService worlds;
    private final ParticipantDirectory participants;
    private final SessionPresentationService presentations;

    /**
     * @param sessions     session reads
     * @param viewers      access check of the caller
     * @param worlds       world titles
     * @param participants head count
     * @param presentations the lesson presentation on the projector
     */
    public DefaultScreenSessionService(SessionQuery sessions, SessionViewerAccess viewers, WorldConfigService worlds,
            ParticipantDirectory participants, SessionPresentationService presentations) {
        this.sessions = sessions;
        this.viewers = viewers;
        this.worlds = worlds;
        this.participants = participants;
        this.presentations = presentations;
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public ScreenSessionResponse getScreenSession(UUID sessionId) {
        SessionSnapshot snapshot = sessions.snapshot(sessionId);
        return new ScreenSessionResponse(snapshot, sessions.joinUrl(snapshot.code()),
                worlds.worldSummary(snapshot.worldKey(), snapshot.worldVersion()).title(),
                participants.listBySession(sessionId).size(), presentations.presentation(sessionId));
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public ScreenSessionResponse getScreenSession(NrPrincipal caller, UUID sessionId) {
        viewers.requireViewer(caller, sessionId);
        return getScreenSession(sessionId);
    }
}
