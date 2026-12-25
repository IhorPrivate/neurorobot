package ua.nure.neurorobot.participants.dto;

import java.util.List;

/**
 * Payload of the realtime event {@code participant.status} (events.md section 4).
 *
 * @param participant the participant after the change
 * @param stage       the participant's current stage, 0..6
 * @param stages      the stage rows of the participant, one per level
 * @param change      {@code JOINED}, {@code RECOVERED}, {@code READY}, {@code NOT_READY}, {@code WAITING},
 *                    {@code ONLINE} or {@code OFFLINE}
 */
public record ParticipantStatusData(ParticipantDto participant, int stage, List<StageProgressDto> stages, String change) {
}
