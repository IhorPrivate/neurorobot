package ua.nure.neurorobot.participants.service;

import java.time.Duration;
import java.time.Instant;
import ua.nure.neurorobot.participants.dto.ParticipantDto;
import ua.nure.neurorobot.participants.dto.StageProgressDto;
import ua.nure.neurorobot.participants.model.Participant;
import ua.nure.neurorobot.participants.model.StageProgress;

/** Entity to DTO mapping of the module. */
final class ParticipantMapper {

    private ParticipantMapper() {
    }

    /**
     * Maps a participant; {@code online} follows decision g.1: a socket is open or a sign of life is younger than the timeout.
     *
     * @param participant the entity
     * @param now         application clock
     * @param timeout     presence timeout
     * @return the DTO
     */
    static ParticipantDto toDto(Participant participant, Instant now, Duration timeout) {
        return toDto(participant, participant.isConnected(), participant.getLastSeenAt(), now, timeout);
    }

    /**
     * Maps a participant with presence values that are fresher than the loaded entity (after a targeted update).
     *
     * @param participant the entity
     * @param connected   a socket is open
     * @param lastSeenAt  last sign of life, or null
     * @param now         application clock
     * @param timeout     presence timeout
     * @return the DTO
     */
    static ParticipantDto toDto(Participant participant, boolean connected, Instant lastSeenAt, Instant now, Duration timeout) {
        boolean online = connected || (lastSeenAt != null && !lastSeenAt.isBefore(now.minus(timeout)));
        return new ParticipantDto(participant.getId(), participant.getAlias(), participant.getRobotName(),
                participant.getAvatar(), participant.getStatus(), online, participant.getJoinedAt(), lastSeenAt);
    }

    /**
     * Whether the participant counts as online.
     *
     * @param participant the entity
     * @param now         application clock
     * @param timeout     presence timeout
     * @return true when connected or seen within the timeout
     */
    static boolean online(Participant participant, Instant now, Duration timeout) {
        return toDto(participant, now, timeout).online();
    }

    /**
     * Maps a stage row.
     *
     * @param row         the entity
     * @param maxAttempts limit of the level
     * @return the DTO
     */
    static StageProgressDto toDto(StageProgress row, int maxAttempts) {
        return new StageProgressDto(row.getId().getStageNo(), row.getStatus(), row.getAttemptsUsed(), maxAttempts,
                row.getUnlockedAt(), row.getClosedAt());
    }
}
