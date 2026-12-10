package ua.nure.neurorobot.support;

import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Rows a test needs before it can write anything that belongs to a session: one admin account, one world version
 * and one session in LOBBY, inserted with plain SQL so that the fixture depends on no feature. Each fixture uses
 * its own admin, world and code, so fixtures never collide.
 *
 * @param adminId      id of the admin account
 * @param worldKey     key of the world version ({@code 1.0.0})
 * @param sessionId    id of the session
 * @param sessionCode  join code of the session
 */
public record SessionFixture(UUID adminId, String worldKey, UUID sessionId, String sessionCode) {

    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    /**
     * Inserts the rows.
     *
     * @param jdbc      database access
     * @param expiresAt value of {@code game_sessions.expires_at}
     * @return the ids of the inserted rows
     */
    public static SessionFixture create(JdbcTemplate jdbc, Instant expiresAt) {
        UUID adminId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String worldKey = "it-world-" + suffix;
        String code = randomCode();
        jdbc.update("INSERT INTO admin_accounts (id, username, password_hash) VALUES (?, ?, ?)",
                adminId, "it-admin-" + suffix, "not-a-real-hash");
        jdbc.update("INSERT INTO world_modules (world_key, world_version, manifest, content_sha256) "
                + "VALUES (?, '1.0.0', '{}'::jsonb, ?)", worldKey, hex64());
        jdbc.update("INSERT INTO game_sessions (id, code, admin_id, world_key, world_version, session_seed, "
                        + "screen_token_hash, create_command_id, expires_at) VALUES (?, ?, ?, ?, '1.0.0', ?, ?, ?, ?)",
                sessionId, code, adminId, worldKey, 42L, hex64(), UUID.randomUUID(), Timestamp.from(expiresAt));
        return new SessionFixture(adminId, worldKey, sessionId, code);
    }

    /**
     * Removes the rows again (the session first; its dependants go through {@code ON DELETE CASCADE}).
     *
     * @param jdbc database access
     */
    public void delete(JdbcTemplate jdbc) {
        jdbc.update("DELETE FROM game_sessions WHERE id = ?", sessionId);
        jdbc.update("DELETE FROM world_modules WHERE world_key = ?", worldKey);
        jdbc.update("DELETE FROM admin_accounts WHERE id = ?", adminId);
    }

    private static String randomCode() {
        StringBuilder code = new StringBuilder(6);
        for (int i = 0; i < 6; i++) {
            code.append(CODE_ALPHABET.charAt(RANDOM.nextInt(CODE_ALPHABET.length())));
        }
        return code.toString();
    }

    private static String hex64() {
        return (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", "");
    }
}
