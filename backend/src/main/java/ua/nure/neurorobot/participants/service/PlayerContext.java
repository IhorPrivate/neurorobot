package ua.nure.neurorobot.participants.service;

import java.util.UUID;
import ua.nure.neurorobot.sessions.service.ParticipantActivity;
import ua.nure.neurorobot.sessions.service.SessionState;

/**
 * The locked state a handler works on.
 *
 * @param participantId    the participant
 * @param sessionId        its session
 * @param session          session state under the shared lock
 * @param activity         facts for the guards
 * @param worldKey         world of the session
 * @param worldVersion     world version of the session
 * @param currentModelId   current model, null only before the initial model exists
 * @param walletBalance    balance before the command
 * @param stateVersion     version before the command
 * @param nextStateVersion version the command will commit ({@code stateVersion + 1}); put it into the response
 */
public record PlayerContext(
        UUID participantId,
        UUID sessionId,
        SessionState session,
        ParticipantActivity activity,
        String worldKey,
        String worldVersion,
        UUID currentModelId,
        int walletBalance,
        long stateVersion,
        long nextStateVersion) {}
