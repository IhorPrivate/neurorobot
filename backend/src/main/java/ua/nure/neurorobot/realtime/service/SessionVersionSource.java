package ua.nure.neurorobot.realtime.service;

import java.util.UUID;

/** SPI implemented by {@code sessions}: the session version stamped on every envelope. */
public interface SessionVersionSource {

    /** Committed {@code game_sessions.state_version}. */
    long currentVersion(UUID sessionId);
}
