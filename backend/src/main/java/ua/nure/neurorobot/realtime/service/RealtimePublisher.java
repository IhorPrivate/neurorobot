package ua.nure.neurorobot.realtime.service;

/** The only way a module sends something over the socket. */
public interface RealtimePublisher {

    /**
     * Sends the message after the current transaction commits (immediately when there is none); drops it on
     * rollback. Adds the envelope: id, at, sessionVersion.
     */
    void publishAfterCommit(RealtimeMessage message);

    /** Like {@link #publishAfterCommit} but merges with pending messages of the same key inside {@code windowMs}. */
    void publishCoalesced(String key, long windowMs, RealtimeMessage message);

    /** Closes every socket of a principal name (token revoked). */
    void disconnect(String principalName);
}
