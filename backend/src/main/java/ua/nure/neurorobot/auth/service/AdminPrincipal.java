package ua.nure.neurorobot.auth.service;

import java.util.UUID;

/** The teacher. Name: the admin id. */
public record AdminPrincipal(UUID adminId, String username) implements NrPrincipal {
    @Override public Role role() { return Role.ADMIN; }
    @Override public String getName() { return adminId.toString(); }
}
