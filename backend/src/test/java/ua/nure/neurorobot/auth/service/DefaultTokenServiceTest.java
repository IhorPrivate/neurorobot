package ua.nure.neurorobot.auth.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.auth.config.AuthProperties;
import ua.nure.neurorobot.infra.config.NeurorobotProperties;

class DefaultTokenServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    private static final String PEPPER = "unit-test-pepper-0123456789abcdef0123";

    private final DefaultTokenService secure = service(true);

    private static DefaultTokenService service(boolean cookieSecure) {
        AuthProperties auth = new AuthProperties(new AuthProperties.Admin("teacher", "local-dev-password"), Duration.ofHours(12), PEPPER);
        NeurorobotProperties platform = new NeurorobotProperties("http://localhost:5173",
                new NeurorobotProperties.Docs(false),
                new NeurorobotProperties.Web(cookieSecure, 65536),
                new NeurorobotProperties.Limits(40, 200, Duration.ofHours(4), Duration.ofMinutes(30), Duration.ofSeconds(45)),
                new NeurorobotProperties.RateLimits(5, 10, 5, 30, 120, 30),
                new NeurorobotProperties.Purge(Duration.ofMinutes(10), Duration.ofHours(24)));
        return new DefaultTokenService(auth, platform, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    // red when: the token has fewer than 32 random bytes or is padded, or two calls return the same token
    @Test
    void U01_newToken_is32RandomBytesBase64UrlWithoutPadding() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 100; i++) {
            String token = secure.newToken();

            assertThat(token).hasSize(43).matches("^[A-Za-z0-9_-]{43}$");
            assertThat(Base64.getUrlDecoder().decode(token)).hasSize(32);
            seen.add(token);
        }
        assertThat(seen).hasSize(100);
    }

    // red when: the digest is not SHA-256 or the hex is upper case
    @Test
    void U02_hash_isLowerCaseHexSha256() {
        assertThat(secure.hash("abc")).isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    // red when: a letter outside the alphabet (O, I, 0, 1) can be produced or the shape is not XXXX-XXXX
    @Test
    void U03_newRecoveryCode_matchesTheAlphabetAndShape() {
        for (int i = 0; i < 1000; i++) {
            assertThat(secure.newRecoveryCode()).matches("^[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}$");
        }
    }

    // red when: the code is not upper-cased or separators are not dropped, or the session id is left out of the message
    @Test
    void U04_recoveryHash_isHmacOfSessionAndNormalisedCode() throws Exception {
        UUID sessionId = UUID.fromString("11111111-2222-3333-4444-555555555555");
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(PEPPER.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String expected = HexFormat.of().formatHex(mac.doFinal((sessionId + ":ABCDEFGH").getBytes(StandardCharsets.UTF_8)));

        assertThat(secure.recoveryHash(sessionId, "ABCD-EFGH")).isEqualTo(expected);
        assertThat(secure.recoveryHash(sessionId, "abcd efgh")).isEqualTo(expected);
        assertThat(secure.recoveryHash(UUID.fromString("99999999-2222-3333-4444-555555555555"), "ABCD-EFGH")).isNotEqualTo(expected);
    }

    // red when: an attribute (HttpOnly, Secure, SameSite, Path, Max-Age) or a cookie name is wrong, or Secure ignores the setting
    @Test
    void U05_cookieHeader_carriesTheContractAttributesPerRole() {
        Instant expiresAt = NOW.plus(Duration.ofHours(12));

        assertThat(secure.cookieHeader(Role.ADMIN, "abc123", expiresAt))
                .contains("nr_admin=abc123", "HttpOnly", "Secure", "SameSite=Strict", "Path=/", "Max-Age=43200");
        assertThat(secure.cookieHeader(Role.PARTICIPANT, "abc123", expiresAt)).startsWith("nr_player=abc123");
        assertThat(secure.cookieHeader(Role.SCREEN, "abc123", expiresAt)).startsWith("nr_screen=abc123");
        assertThat(service(false).cookieHeader(Role.ADMIN, "abc123", expiresAt))
                .contains("HttpOnly", "SameSite=Strict")
                .doesNotContain("Secure");
    }

    // red when: the negative remaining time is not clamped to zero
    @Test
    void U06_cookieHeader_withExpiryInThePast_hasMaxAgeZero() {
        assertThat(secure.cookieHeader(Role.ADMIN, "abc123", NOW.minusSeconds(100))).contains("Max-Age=0").doesNotContain("Max-Age=-");
    }

    // red when: the clearing cookie has a value, a positive Max-Age or another path
    @Test
    void U07_clearCookieHeader_hasEmptyValueAndMaxAgeZero() {
        String header = secure.clearCookieHeader(Role.ADMIN);

        assertThat(header).startsWith("nr_admin=;").contains("Max-Age=0", "Path=/");
    }
}
