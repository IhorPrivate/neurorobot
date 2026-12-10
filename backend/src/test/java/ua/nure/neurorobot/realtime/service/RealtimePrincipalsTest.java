package ua.nure.neurorobot.realtime.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.Principal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import ua.nure.neurorobot.auth.service.ParticipantPrincipal;

/** Row U14. */
class RealtimePrincipalsTest {

    private final ParticipantPrincipal principal = new ParticipantPrincipal(UUID.randomUUID(), UUID.randomUUID());

    // U14: goes red when an Authentication is not unwrapped (empty returned for it).
    @Test
    void U14_of_unwrapsOnlyApplicationPrincipals() {
        Principal plain = () -> "plain";

        assertThat(RealtimePrincipals.of(principal)).containsSame(principal);
        assertThat(RealtimePrincipals.of(new TestingAuthenticationToken(principal, ""))).containsSame(principal);
        assertThat(RealtimePrincipals.of(new TestingAuthenticationToken("someone", ""))).isEmpty();
        assertThat(RealtimePrincipals.of(plain)).isEmpty();
        assertThat(RealtimePrincipals.of(null)).isEmpty();
    }
}
