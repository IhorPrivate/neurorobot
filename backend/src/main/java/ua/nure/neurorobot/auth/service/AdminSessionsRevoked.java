package ua.nure.neurorobot.auth.service;

import java.util.UUID;

/**
 * Published by {@code auth} after every token of an admin was revoked; {@code realtime} closes the admin's sockets.
 *
 * @param adminId the admin whose tokens were revoked
 */
public record AdminSessionsRevoked(UUID adminId) {
}
