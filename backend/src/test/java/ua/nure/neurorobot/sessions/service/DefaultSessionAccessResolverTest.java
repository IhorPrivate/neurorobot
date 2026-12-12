package ua.nure.neurorobot.sessions.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.auth.service.AdminPrincipal;
import ua.nure.neurorobot.auth.service.NrPrincipal;
import ua.nure.neurorobot.auth.service.ParticipantPrincipal;
import ua.nure.neurorobot.auth.service.ScreenPrincipal;
import ua.nure.neurorobot.infra.config.NeurorobotProperties;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.sessions.repository.GameSessionRepository;

/** Row U25: who may look at a session (architecture b.2). */
class DefaultSessionAccessResolverTest {

    private static final UUID SESSION = UUID.fromString("00000000-0000-0000-0000-0000000000b1");
    private static final UUID OWNER = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID STRANGER = UUID.fromString("00000000-0000-0000-0000-0000000000a2");

    private final GameSessionRepository sessions = mock(GameSessionRepository.class);
    private final NeurorobotProperties properties = new NeurorobotProperties("http://localhost:5173",
            new NeurorobotProperties.Docs(false), new NeurorobotProperties.Web(true, 65_536L),
            new NeurorobotProperties.Limits(40, 200, Duration.ofHours(4), Duration.ofMinutes(30), Duration.ofSeconds(45)),
            new NeurorobotProperties.RateLimits(5, 10, 5, 30, 120, 30),
            new NeurorobotProperties.Purge(Duration.ofMinutes(10), Duration.ofHours(24)));
    private final DefaultSessionQuery query = new DefaultSessionQuery(sessions, mock(SessionMapper.class), properties);
    private final DefaultSessionAccessResolver resolver = new DefaultSessionAccessResolver(sessions, query);

    private static ProblemCode codeOf(Runnable action) {
        try {
            action.run();
        } catch (ApiException e) {
            return e.code();
        }
        return null;
    }

    // red when: an unknown session is FORBIDDEN (or passes), another teacher passes, or a screen of another session is
    // accepted for any session (a principal-type check without the session id comparison)
    @Test
    void U25_requireOwnedByAndRequireViewer_bindThePrincipalToTheSession() {
        when(sessions.existsByIdAndAdminId(SESSION, OWNER)).thenReturn(true);
        when(sessions.existsById(SESSION)).thenReturn(true);
        UUID unknown = UUID.randomUUID();
        when(sessions.existsById(unknown)).thenReturn(false);

        query.requireOwnedBy(OWNER, SESSION);
        assertThat(codeOf(() -> query.requireOwnedBy(STRANGER, SESSION))).isEqualTo(ProblemCode.FORBIDDEN);
        assertThat(codeOf(() -> query.requireOwnedBy(OWNER, unknown))).isEqualTo(ProblemCode.SESSION_NOT_FOUND);

        NrPrincipal ownScreen = new ScreenPrincipal(SESSION);
        NrPrincipal otherScreen = new ScreenPrincipal(UUID.randomUUID());
        NrPrincipal participant = new ParticipantPrincipal(UUID.randomUUID(), SESSION);
        NrPrincipal owner = new AdminPrincipal(OWNER, "owner");
        NrPrincipal stranger = new AdminPrincipal(STRANGER, "stranger");

        resolver.requireViewer(ownScreen, SESSION);
        resolver.requireViewer(owner, SESSION);
        assertThat(codeOf(() -> resolver.requireViewer(otherScreen, SESSION))).as("screen of another session")
                .isEqualTo(ProblemCode.FORBIDDEN);
        assertThat(codeOf(() -> resolver.requireViewer(participant, SESSION))).as("participant of the same session")
                .isEqualTo(ProblemCode.FORBIDDEN);
        assertThat(codeOf(() -> resolver.requireViewer(stranger, SESSION))).as("admin who does not own it")
                .isEqualTo(ProblemCode.FORBIDDEN);
        assertThat(codeOf(() -> resolver.requireViewer(owner, unknown))).as("unknown session for an admin")
                .isEqualTo(ProblemCode.SESSION_NOT_FOUND);
    }
}
