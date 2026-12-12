package ua.nure.neurorobot.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.auth.dto.ScreenAccessRequest;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;

/** Row U28: the exchange of a screen token for the screen cookie. */
class DefaultScreenAccessServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    private static final UUID SESSION = UUID.fromString("00000000-0000-0000-0000-0000000000b1");
    private static final String TOKEN = "T".repeat(43);
    private static final String HASH = "h".repeat(64);

    private final SessionAccessResolver sessions = mock(SessionAccessResolver.class);
    private final TokenService tokens = mock(TokenService.class);
    private final DefaultScreenAccessService service =
            new DefaultScreenAccessService(sessions, tokens, Clock.fixed(NOW, ZoneOffset.UTC));

    private static ApiException refusal(Runnable action) {
        try {
            action.run();
        } catch (ApiException e) {
            return e;
        }
        throw new AssertionError("an ApiException was expected");
    }

    private void assertInvalid(ScreenAccessRequest request, String why) {
        ApiException e = refusal(() -> service.openScreenAccess(SESSION, request));

        assertThat(e.code()).as(why).isEqualTo(ProblemCode.SCREEN_TOKEN_INVALID);
        assertThat(e.getMessage()).as(why + ": one detail for every failure").isEqualTo("The screen token is not valid for this session.");
    }

    // red when: the comparison of the token's session with the path session is skipped (a token of another session is
    // accepted), an expired session is accepted, the failures differ in their detail, or the cookie is not the screen
    // cookie of the token until the session's expiry
    @Test
    void U28_openScreenAccess_wrongOtherOrExpired_isScreenTokenInvalid_validTokenGetsTheCookie() {
        when(tokens.hash(TOKEN)).thenReturn(HASH);
        ScreenAccessRequest request = new ScreenAccessRequest(TOKEN);

        when(sessions.sessionIdForScreenToken(HASH)).thenReturn(Optional.empty());
        assertInvalid(request, "unknown token");

        when(sessions.sessionIdForScreenToken(HASH)).thenReturn(Optional.of(UUID.randomUUID()));
        when(sessions.sessionExpiresAt(SESSION)).thenReturn(Optional.of(NOW.plusSeconds(3_600)));
        assertInvalid(request, "token of another session");

        when(sessions.sessionIdForScreenToken(HASH)).thenReturn(Optional.of(SESSION));
        when(sessions.sessionExpiresAt(SESSION)).thenReturn(Optional.of(NOW.minusSeconds(1)));
        assertInvalid(request, "expired session");

        when(sessions.sessionExpiresAt(SESSION)).thenReturn(Optional.of(NOW));
        assertInvalid(request, "expires exactly now");

        when(sessions.sessionExpiresAt(SESSION)).thenReturn(Optional.empty());
        assertInvalid(request, "purged session");

        assertInvalid(null, "no request");
        assertInvalid(new ScreenAccessRequest(null), "no token");
        assertInvalid(new ScreenAccessRequest("   "), "blank token");

        Instant expiresAt = NOW.plusSeconds(3_600);
        when(sessions.sessionExpiresAt(SESSION)).thenReturn(Optional.of(expiresAt));
        when(tokens.cookieHeader(Role.SCREEN, TOKEN, expiresAt)).thenReturn("nr_screen=" + TOKEN + "; HttpOnly");

        ScreenAccessResult result = service.openScreenAccess(SESSION, request);

        assertThat(result.response().sessionId()).isEqualTo(SESSION);
        assertThat(result.response().expiresAt()).isEqualTo(expiresAt);
        assertThat(result.setCookie()).isEqualTo("nr_screen=" + TOKEN + "; HttpOnly");
        verify(tokens).cookieHeader(Role.SCREEN, TOKEN, expiresAt);
    }
}
