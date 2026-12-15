package ua.nure.neurorobot.auth.service;

import java.security.Principal;

/** Authenticated caller of a REST request or a STOMP connection. */
public sealed interface NrPrincipal extends Principal permits AdminPrincipal, ParticipantPrincipal, ScreenPrincipal {

    /** The caller's role. */
    Role role();
}
