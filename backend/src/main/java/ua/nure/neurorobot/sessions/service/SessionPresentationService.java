package ua.nure.neurorobot.sessions.service;

import java.util.UUID;
import ua.nure.neurorobot.sessions.dto.PresentationCommandRequest;
import ua.nure.neurorobot.sessions.dto.PresentationDto;

/**
 * The lesson presentation on the projector of a session: its own version and event, not a session command
 * (architecture section b.3, decision g.18). Read by {@code sync} for the screen snapshot.
 */
public interface SessionPresentationService {

    /**
     * The stored presentation of a session.
     *
     * @param sessionId the session
     * @return the stored version; the stored slide while the session is LOBBY or ACTIVE, null otherwise or when none is shown
     * @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND
     */
    PresentationDto presentation(UUID sessionId);

    /**
     * The stored presentation of a session for its owning teacher (operation {@code getPresentation}): the same answer as
     * {@link #presentation(UUID)} after the owner check of the command.
     *
     * @param adminId   the teacher; must own the session
     * @param sessionId the session
     * @return the stored version; the stored slide while the session is LOBBY or ACTIVE, null otherwise or when none is shown
     * @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND, FORBIDDEN
     */
    PresentationDto ownedPresentation(UUID adminId, UUID sessionId);

    /**
     * Shows a slide on the projector, changes it or takes the presentation off. Idempotent by {@code commandId}: the
     * repeat of the last accepted command returns the stored state and changes nothing. Publishes
     * {@code presentation.updated} to the screen of the session after the commit; the session version does not change.
     *
     * @param adminId   the teacher; must own the session
     * @param sessionId the session
     * @param request   command id, the presentation version the client saw, the slide (null: off)
     * @return the presentation after the command, and whether it was a replay
     * @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND, FORBIDDEN, COMMAND_ID_REUSED,
     *                                                     STATE_VERSION_CONFLICT, SESSION_FINISHED
     */
    PresentationOutcome setPresentation(UUID adminId, UUID sessionId, PresentationCommandRequest request);
}
