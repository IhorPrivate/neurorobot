package ua.nure.neurorobot.sessions.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.sessions.dto.AdminSessionListResponse;
import ua.nure.neurorobot.sessions.dto.CreateSessionRequest;
import ua.nure.neurorobot.sessions.dto.CreateSessionResponse;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.model.GameSession;
import ua.nure.neurorobot.sessions.repository.GameSessionRepository;
import ua.nure.neurorobot.worlds.dto.WorldSummaryDto;
import ua.nure.neurorobot.worlds.service.WorldConfigService;

/** Rows U24 and U37: the service around the creation and the pipeline. */
class DefaultSessionServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:30:00Z");
    private static final UUID ADMIN = UUID.fromString("00000000-0000-0000-0000-0000000000a1");

    private final SessionCreation creation = mock(SessionCreation.class);
    private final SessionCommandPipeline pipeline = mock(SessionCommandPipeline.class);
    private final GameSessionRepository sessions = mock(GameSessionRepository.class);
    private final WorldConfigService worlds = mock(WorldConfigService.class);
    private final SessionMapper mapper = new SessionMapper(new DefaultSessionClock(Clock.fixed(NOW, ZoneOffset.UTC)));
    private final DefaultSessionService service = new DefaultSessionService(creation, pipeline, sessions, mapper, worlds);

    private final CreateSessionRequest request = new CreateSessionRequest(UUID.randomUUID(), "robotics", "1.0.0");

    // red when: the service does not retry after a DataIntegrityViolationException (the first failure escapes), retries
    // more than once, or swallows the second failure
    @Test
    void U24_createSession_retriesOnceAfterAnIntegrityViolation_aSecondFailurePropagates() {
        CreateSessionResponse answer = mock(CreateSessionResponse.class);
        when(creation.create(ADMIN, request)).thenThrow(new DataIntegrityViolationException("uq_one_live_session_per_admin"))
                .thenReturn(answer);

        assertThat(service.createSession(ADMIN, request)).isSameAs(answer);
        verify(creation, times(2)).create(ADMIN, request);

        SessionCreation failing = mock(SessionCreation.class);
        when(failing.create(ADMIN, request)).thenThrow(new DataIntegrityViolationException("first"))
                .thenThrow(new DataIntegrityViolationException("second"));
        DefaultSessionService twice = new DefaultSessionService(failing, pipeline, sessions, mapper, worlds);

        assertThatThrownBy(() -> twice.createSession(ADMIN, request))
                .isInstanceOf(DataIntegrityViolationException.class).hasMessageContaining("second");
        verify(failing, times(2)).create(ADMIN, request);
    }

    private GameSession row(String worldKey, Instant createdAt) {
        GameSession s = new GameSession();
        ReflectionTestUtils.setField(s, "id", UUID.randomUUID());
        s.setCode("ABC234");
        s.setAdminId(ADMIN);
        s.setWorldKey(worldKey);
        s.setWorldVersion("1.0.0");
        s.setStatus(SessionStatus.LOBBY);
        s.setCreatedAt(createdAt);
        s.setExpiresAt(NOW.plusSeconds(3_600));
        return s;
    }

    // red when: the title of an unknown world fails the whole list (no fallback to the world key), the page is not the
    // first 20, or a known world shows its key instead of its title
    @Test
    void U37_listAdminSessions_worldTitleFallsBackToTheWorldKey_askedForTheFirstTwenty() {
        GameSession known = row("robotics", NOW.minusSeconds(10));
        GameSession ghost = row("ghost-world", NOW.minusSeconds(20));
        when(sessions.findForAdminList(ADMIN, PageRequest.of(0, 20))).thenReturn(List.of(known, ghost));
        WorldSummaryDto summary = mock(WorldSummaryDto.class);
        when(summary.title()).thenReturn("Robot Navigation");
        when(worlds.worldSummary("robotics", "1.0.0")).thenReturn(summary);
        when(worlds.worldSummary("ghost-world", "1.0.0")).thenThrow(new ApiException(ProblemCode.WORLD_NOT_FOUND, "no such world"));

        AdminSessionListResponse list = service.listAdminSessions(ADMIN);

        assertThat(list.items()).hasSize(2);
        assertThat(list.items().get(0).worldTitle()).isEqualTo("Robot Navigation");
        assertThat(list.items().get(0).session().id()).isEqualTo(known.getId());
        assertThat(list.items().get(0).createdAt()).isEqualTo(NOW.minusSeconds(10));
        assertThat(list.items().get(1).worldTitle()).isEqualTo("ghost-world");
        assertThat(list.items().get(1).session().id()).isEqualTo(ghost.getId());
        verify(sessions).findForAdminList(any(UUID.class), any(PageRequest.class));
    }
}
