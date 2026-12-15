package ua.nure.neurorobot.realtime.service;

/** Destination families of events.md. */
public enum Audience {
    /** {@code /topic/session.{sessionId}} */
    SESSION,
    /** {@code /user/queue/player} of {@code participantId} */
    PLAYER,
    /** {@code /topic/admin.{sessionId}} */
    ADMIN,
    /** {@code /topic/screen.{sessionId}} */
    SCREEN
}
