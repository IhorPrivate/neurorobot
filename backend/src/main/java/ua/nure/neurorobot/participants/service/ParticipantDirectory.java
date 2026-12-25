package ua.nure.neurorobot.participants.service;

import java.util.List;
import java.util.UUID;
import ua.nure.neurorobot.participants.dto.ParticipantDto;
import ua.nure.neurorobot.participants.dto.StageProgressDto;

/** Read access to participants for other modules. */
public interface ParticipantDirectory {

    /** @throws ua.nure.neurorobot.infra.error.ApiException PARTICIPANT_NOT_FOUND */
    ParticipantDto get(UUID participantId);

    /** Participants of a session in join order. */
    List<ParticipantDto> listBySession(UUID sessionId);

    /** Ids of the participants of a session, for listeners of session events. */
    List<UUID> idsBySession(UUID sessionId);

    /** The stage rows of a participant, one per level. */
    List<StageProgressDto> stages(UUID participantId);

    /** Unlocked read of the state a handler would see; {@code nextStateVersion} equals {@code stateVersion}. */
    PlayerContext context(UUID participantId);

    /** Session of a participant. */
    UUID sessionIdOf(UUID participantId);

    /** @throws ua.nure.neurorobot.infra.error.ApiException PARTICIPANT_NOT_FOUND when not in that session */
    void requireInSession(UUID participantId, UUID sessionId);
}
