package ua.nure.neurorobot.sessions.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import ua.nure.neurorobot.infra.config.NeurorobotProperties;
import ua.nure.neurorobot.sessions.dto.SessionSnapshot;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.model.GameSession;
import ua.nure.neurorobot.sessions.repository.GameSessionRepository;

/** Row U26: the projections of the session entity and the join URL. */
class SessionMapperTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:30:00Z");
    private static final UUID SESSION = UUID.fromString("00000000-0000-0000-0000-0000000000b1");

    private final SessionMapper mapper = new SessionMapper(new DefaultSessionClock(Clock.fixed(NOW, ZoneOffset.UTC)));

    private static NeurorobotProperties properties(String baseUrl) {
        return new NeurorobotProperties(baseUrl, new NeurorobotProperties.Docs(false), new NeurorobotProperties.Web(true, 65_536L),
                new NeurorobotProperties.Limits(40, 200, Duration.ofHours(4), Duration.ofMinutes(30), Duration.ofSeconds(45)),
                new NeurorobotProperties.RateLimits(5, 10, 5, 30, 120, 30),
                new NeurorobotProperties.Purge(Duration.ofMinutes(10), Duration.ofHours(24)));
    }

    // red when: effective time equals elapsed time (the pauses are not excluded), the pause message or the server time
    // is dropped, or the state and timing projections swap a field
    @Test
    void U26_toSnapshotToStateToTiming_andJoinUrlWithoutATrailingSlash() {
        GameSession s = new GameSession();
        ReflectionTestUtils.setField(s, "id", SESSION);
        s.setCode("XYZ789");
        s.setAdminId(UUID.randomUUID());
        s.setWorldKey("robotics");
        s.setWorldVersion("1.0.0");
        s.setStatus(SessionStatus.ACTIVE);
        s.setCurrentStage(2);
        s.setPaused(true);
        s.setPauseMessage("Look up");
        s.setPauseStartedAt(NOW.minusSeconds(100));
        s.setPauseTotalMs(50_000L);
        s.setStateVersion(9L);
        s.setStartedAt(NOW.minusSeconds(600));
        s.setExpiresAt(NOW.plusSeconds(7_200));

        SessionSnapshot snapshot = mapper.toSnapshot(s);

        assertThat(snapshot.id()).isEqualTo(SESSION);
        assertThat(snapshot.code()).isEqualTo("XYZ789");
        assertThat(snapshot.status()).isEqualTo(SessionStatus.ACTIVE);
        assertThat(snapshot.stage()).isEqualTo(2);
        assertThat(snapshot.paused()).isTrue();
        assertThat(snapshot.pauseMessage()).isEqualTo("Look up");
        assertThat(snapshot.version()).isEqualTo(9L);
        assertThat(snapshot.worldKey()).isEqualTo("robotics");
        assertThat(snapshot.worldVersion()).isEqualTo("1.0.0");
        assertThat(snapshot.startedAt()).isEqualTo(NOW.minusSeconds(600));
        assertThat(snapshot.endedAt()).isNull();
        assertThat(snapshot.expiresAt()).isEqualTo(NOW.plusSeconds(7_200));
        assertThat(snapshot.elapsedMs()).isEqualTo(600_000L);
        assertThat(snapshot.effectiveElapsedMs()).as("600 s - 50 s finished pause - 100 s running pause").isEqualTo(450_000L);
        assertThat(snapshot.serverTime()).isEqualTo(NOW);

        assertThat(mapper.toState(s)).isEqualTo(new SessionState(SessionStatus.ACTIVE, 2, true, 9L));
        assertThat(mapper.toTiming(s)).isEqualTo(new SessionTiming(NOW.minusSeconds(600), null, true, NOW.minusSeconds(100), 50_000L));

        GameSessionRepository sessions = mock(GameSessionRepository.class);
        assertThat(new DefaultSessionQuery(sessions, mapper, properties("http://localhost:5173/")).joinUrl("ABC234"))
                .isEqualTo("http://localhost:5173/player/join?code=ABC234");
        assertThat(new DefaultSessionQuery(sessions, mapper, properties("https://play.example.org")).joinUrl("ABC234"))
                .isEqualTo("https://play.example.org/player/join?code=ABC234");
    }
}
