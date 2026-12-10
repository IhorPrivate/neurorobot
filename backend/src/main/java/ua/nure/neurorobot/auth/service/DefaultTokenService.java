package ua.nure.neurorobot.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.auth.config.AuthProperties;
import ua.nure.neurorobot.infra.config.NeurorobotProperties;

/** Real {@link TokenService}: random tokens, SHA-256 token hashes, HMAC recovery hashes and cookie headers. */
@Service
public class DefaultTokenService implements TokenService {

    private static final String RECOVERY_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int RECOVERY_LENGTH = 8;
    private static final int TOKEN_BYTES = 32;
    private static final String HMAC = "HmacSHA256";

    private final SecureRandom random = new SecureRandom();
    private final AuthProperties auth;
    private final NeurorobotProperties platform;
    private final Clock clock;

    /**
     * @param auth     auth configuration (recovery pepper)
     * @param platform platform configuration (cookie Secure attribute)
     * @param clock    application clock
     */
    public DefaultTokenService(AuthProperties auth, NeurorobotProperties platform, Clock clock) {
        this.auth = auth;
        this.platform = platform;
        this.clock = clock;
    }

    /** {@inheritDoc} */
    @Override
    public String newToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** {@inheritDoc} */
    @Override
    public String hash(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    /** {@inheritDoc} */
    @Override
    public String newRecoveryCode() {
        StringBuilder code = new StringBuilder(RECOVERY_LENGTH + 1);
        for (int i = 0; i < RECOVERY_LENGTH; i++) {
            if (i == RECOVERY_LENGTH / 2) {
                code.append('-');
            }
            code.append(RECOVERY_ALPHABET.charAt(random.nextInt(RECOVERY_ALPHABET.length())));
        }
        return code.toString();
    }

    /** {@inheritDoc} */
    @Override
    public String recoveryHash(UUID sessionId, String recoveryCode) {
        String message = sessionId + ":" + normalise(recoveryCode);
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(auth.recoveryPepper().getBytes(StandardCharsets.UTF_8), HMAC));
            return HexFormat.of().formatHex(mac.doFinal(message.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 is not available", e);
        }
    }

    /** {@inheritDoc} */
    @Override
    public String cookieHeader(Role role, String rawToken, Instant expiresAt) {
        // Rounded up: the instant of issue was taken a few milliseconds before this call, so a TTL of 43200 s
        // must read Max-Age=43200, not 43199.
        Duration left = Duration.between(clock.instant(), expiresAt);
        long seconds = Math.max(0, left.getSeconds() + (left.getNano() > 0 ? 1 : 0));
        return cookie(role, rawToken, seconds);
    }

    /** {@inheritDoc} */
    @Override
    public String clearCookieHeader(Role role) {
        return cookie(role, "", 0);
    }

    private String cookie(Role role, String value, long maxAgeSeconds) {
        return ResponseCookie.from(cookieName(role), value)
                .httpOnly(true)
                .secure(platform.web().cookieSecure())
                .sameSite("Strict")
                .path("/")
                .maxAge(maxAgeSeconds)
                .build()
                .toString();
    }

    private static String cookieName(Role role) {
        return switch (role) {
            case ADMIN -> "nr_admin";
            case PARTICIPANT -> "nr_player";
            case SCREEN -> "nr_screen";
        };
    }

    private static String normalise(String code) {
        StringBuilder out = new StringBuilder();
        for (char c : code.toUpperCase(java.util.Locale.ROOT).toCharArray()) {
            if (RECOVERY_ALPHABET.indexOf(c) >= 0) {
                out.append(c);
            }
        }
        return out.toString();
    }
}
