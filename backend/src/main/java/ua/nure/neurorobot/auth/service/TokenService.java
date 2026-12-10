package ua.nure.neurorobot.auth.service;

import java.time.Instant;
import java.util.UUID;

/** Token primitives shared by every role. */
public interface TokenService {

    /** New opaque token: 32 random bytes, base64url without padding. */
    String newToken();

    /** Lower-case hex SHA-256 of a token; the only form that is stored. */
    String hash(String rawToken);

    /** New recovery code in the form {@code XXXX-XXXX}. */
    String newRecoveryCode();

    /** Lower-case hex HMAC-SHA256 of {@code sessionId + ":" + normalised code} with the configured pepper. */
    String recoveryHash(UUID sessionId, String recoveryCode);

    /** Complete {@code Set-Cookie} header value: HttpOnly, Secure, SameSite=Strict, Path=/, Max-Age until expiry. */
    String cookieHeader(Role role, String rawToken, Instant expiresAt);

    /** {@code Set-Cookie} header value that removes the cookie of a role. */
    String clearCookieHeader(Role role);
}
