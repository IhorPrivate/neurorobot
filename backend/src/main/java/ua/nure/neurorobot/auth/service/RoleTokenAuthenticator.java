package ua.nure.neurorobot.auth.service;

import java.security.Principal;
import java.util.Optional;

/** Extension point of the cookie filter: one bean per role turns a raw cookie value into a principal. */
public interface RoleTokenAuthenticator {

    /** Role this bean serves. */
    Role role();

    /** Cookie it reads: {@code nr_admin}, {@code nr_player} or {@code nr_screen}. */
    String cookieName();

    /** Principal for a valid, unexpired, unrevoked token; empty otherwise. Never throws for a bad token. */
    Optional<NrPrincipal> authenticate(String rawToken);
}
