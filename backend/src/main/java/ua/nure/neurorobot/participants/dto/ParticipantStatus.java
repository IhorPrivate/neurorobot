package ua.nure.neurorobot.participants.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Life-cycle status. Presence is the separate flag {@code online}. */
@Schema(description = "Life-cycle status. Presence is the separate flag `online`.")
public enum ParticipantStatus {
    JOINED,
    READY,
    PLAYING,
    WAITING,
    FINISHED
}
