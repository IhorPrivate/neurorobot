package ua.nure.neurorobot.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Row U29: the screen cookie value becomes a screen principal. */
class ScreenTokenAuthenticatorTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    private static final UUID SESSION = UUID.fromString("00000000-0000-0000-0000-0000000000b1");
    private static final String RAW = "S".repeat(43);
    private static final String HASH = "h".repeat(64);

    private final SessionAccessResolver sessions = mock(SessionAccessResolver.class);
    private final TokenService tokens = mock(TokenService.class);
    private final ScreenTokenAuthenticator authenticator =
            new ScreenTokenAuthenticator(sessions, tokens, Clock.fixed(NOW, ZoneOffset.UTC));

    // red when: a blank value reaches the lookup, an unknown token or an expired session (also the boundary) yields a
    // principal (ignored expiry), the principal is not the screen of the token's session, or role / cookie name change
    @Test
    void U29_authenticate_onlyAValidUnexpiredTokenGivesTheScreenPrincipal() {
        assertThat(authenticator.role()).isEqualTo(Role.SCREEN);
        assertThat(authenticator.cookieName()).isEqualTo("nr_screen");

        assertThat(authenticator.authenticate(null)).isEmpty();
        assertThat(authenticator.authenticate("")).isEmpty();
        assertThat(authenticator.authenticate("   ")).isEmpty();
        verifyNoInteractions(sessions, tokens);

        when(tokens.hash(RAW)).thenReturn(HASH);
        when(sessions.sessionIdForScreenToken(HASH)).thenReturn(Optional.empty());
        assertThat(authenticator.authenticate(RAW)).as("unknown token").isEmpty();

        when(sessions.sessionIdForScreenToken(HASH)).thenReturn(Optional.of(SESSION));
        when(sessions.sessionExpiresAt(SESSION)).thenReturn(Optional.of(NOW.minusSeconds(1)));
        assertThat(authenticator.authenticate(RAW)).as("expired session").isEmpty();
        when(sessions.sessionExpiresAt(SESSION)).thenReturn(Optional.of(NOW));
        assertThat(authenticator.authenticate(RAW)).as("expires exactly now").isEmpty();
        when(sessions.sessionExpiresAt(SESSION)).thenReturn(Optional.empty());
        assertThat(authenticator.authenticate(RAW)).as("purged session").isEmpty();

        when(sessions.sessionExpiresAt(SESSION)).thenReturn(Optional.of(NOW.plusSeconds(1)));
        Optional<NrPrincipal> principal = authenticator.authenticate(RAW);

        assertThat(principal).contains(new ScreenPrincipal(SESSION));
        assertThat(principal.get().role()).isEqualTo(Role.SCREEN);
        assertThat(principal.get().getName()).isEqualTo("screen:" + SESSION);
    }
}
