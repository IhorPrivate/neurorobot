package ua.nure.neurorobot.realtime.service;

import java.util.UUID;

/** The STOMP destinations of {@code docs/contracts/events.md} section 2. */
public final class RealtimeDestinations {

    /** Broker prefix of topics. */
    public static final String TOPIC_PREFIX = "/topic";

    /** Broker prefix of queues. */
    public static final String QUEUE_PREFIX = "/queue";

    /** Prefix of user destinations. */
    public static final String USER_PREFIX = "/user";

    /** Queue of one participant, relative to the user prefix (for {@code convertAndSendToUser}). */
    public static final String PLAYER_QUEUE = "/queue/player";

    /** What a participant subscribes to: {@code /user/queue/player}. */
    public static final String PLAYER_SUBSCRIPTION = USER_PREFIX + PLAYER_QUEUE;

    private RealtimeDestinations() {
    }

    /**
     * Topic of everyone in a session.
     *
     * @param sessionId the session
     * @return {@code /topic/session.{sessionId}}
     */
    public static String session(UUID sessionId) {
        return TOPIC_PREFIX + "/session." + sessionId;
    }

    /**
     * Topic of the teacher of a session.
     *
     * @param sessionId the session
     * @return {@code /topic/admin.{sessionId}}
     */
    public static String admin(UUID sessionId) {
        return TOPIC_PREFIX + "/admin." + sessionId;
    }

    /**
     * Topic of the projector of a session.
     *
     * @param sessionId the session
     * @return {@code /topic/screen.{sessionId}}
     */
    public static String screen(UUID sessionId) {
        return TOPIC_PREFIX + "/screen." + sessionId;
    }
}
