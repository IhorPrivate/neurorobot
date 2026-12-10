package ua.nure.neurorobot.events.api;

import java.util.UUID;

/** Events about one participant's presence and identity. */
public sealed interface ParticipantEvent extends DomainEvent
        permits ParticipantJoined, ParticipantRecovered, ParticipantConnectionChanged {

    /** The participant. */
    UUID participantId();
}
