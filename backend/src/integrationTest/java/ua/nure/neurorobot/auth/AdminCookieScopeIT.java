package ua.nure.neurorobot.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import ua.nure.neurorobot.auth.config.AuthProperties;
import ua.nure.neurorobot.support.AbstractIT;

class AdminCookieScopeIT extends AbstractIT {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AuthProperties auth;

    private UUID adminId;
    private String rawToken;

    /** Inserts a valid admin token row directly, so that these tests need no login and no login bucket. */
    @BeforeEach
    void insertToken() throws Exception {
        adminId = jdbc.queryForObject("SELECT id FROM admin_accounts WHERE username = ?", UUID.class, auth.admin().username());
        rawToken = "it-scope-" + UUID.randomUUID();
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        jdbc.update("INSERT INTO admin_auth_sessions (admin_id, token_hash, expires_at) VALUES (?, ?, ?)",
                adminId, hash, Timestamp.from(Instant.now().plusSeconds(3600)));
    }

    @AfterEach
    void deleteToken() {
        jdbc.update("DELETE FROM admin_auth_sessions WHERE admin_id = ?", adminId);
    }

    private HttpResponse<String> getWithAdminCookie(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri(path)).header("Cookie", "nr_admin=" + rawToken).GET().build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    // red when: the admin cookie authenticates a player path (cookie families mixed), or cookieName() of the admin bean
    // is not nr_admin so the screen path no longer sees the admin
    @Test
    void I07_adminCookie_isRefusedOnThePlayerFamilyAndAcceptedOnTheScreenFamily() throws Exception {
        HttpResponse<String> player = getWithAdminCookie("/api/v1/player/me/snapshot");
        HttpResponse<String> screen = getWithAdminCookie("/api/v1/screen/" + UUID.randomUUID() + "/leaderboard");

        assertThat(player.statusCode()).isEqualTo(401);
        assertThat(screen.statusCode()).isNotIn(401, 403);
    }

    // red when: role() of the admin bean is not ADMIN, so the handshake with ?role=admin never sees the admin
    @Test
    void I08_websocketHandshake_withRoleAdmin_seesTheAdminCookie() throws Exception {
        HttpResponse<String> response = getWithAdminCookie("/ws?role=admin");

        assertThat(response.statusCode()).isNotIn(401, 403);
    }
}
