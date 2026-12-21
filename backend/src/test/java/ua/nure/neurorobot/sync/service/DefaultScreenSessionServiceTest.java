package ua.nure.neurorobot.sync.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Collections;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import ua.nure.neurorobot.auth.service.NrPrincipal;
import ua.nure.neurorobot.auth.service.ScreenPrincipal;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.participants.dto.ParticipantDto;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.sessions.dto.PresentationDto;
import ua.nure.neurorobot.sessions.dto.SessionSnapshot;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.service.SessionPresentationService;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionViewerAccess;
import ua.nure.neurorobot.sync.dto.ScreenSessionResponse;
import ua.nure.neurorobot.worlds.dto.WorldSummaryDto;
import ua.nure.neurorobot.worlds.service.WorldConfigService;

/** Row U34: the projector view of a session. */
class DefaultScreenSessionServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:30:00Z");
    private static final UUID SESSION = UUID.fromString("00000000-0000-0000-0000-0000000000b1");

    private final SessionQuery sessions = mock(SessionQuery.class);
    private final SessionViewerAccess viewers = mock(SessionViewerAccess.class);
    private final WorldConfigService worlds = mock(WorldConfigService.class);
    private final ParticipantDirectory participants = mock(ParticipantDirectory.class);
    private final SessionPresentationService presentations = mock(SessionPresentationService.class);
    private final DefaultScreenSessionService service =
            new DefaultScreenSessionService(sessions, viewers, worlds, participants, presentations);
    private final NrPrincipal screen = new ScreenPrincipal(SESSION);

    // red when: the viewer check runs after the reads or is skipped, a refusal still reads the session, the title is not
    // the world summary's, or the head count is a constant instead of the number of participants
    @Test
    void U34_getScreenSession_viewerCheckFirst_worldTitleAndParticipantCount() {
        SessionSnapshot snapshot = new SessionSnapshot(SESSION, "ABC234", SessionStatus.LOBBY, 0, false, null, 0L, "robotics",
                "1.0.0", null, null, NOW.plusSeconds(7_200), 0L, 0L, NOW);
        when(sessions.snapshot(SESSION)).thenReturn(snapshot);
        when(sessions.joinUrl("ABC234")).thenReturn("http://localhost:5173/player/join?code=ABC234");
        WorldSummaryDto summary = mock(WorldSummaryDto.class);
        when(summary.title()).thenReturn("Robot Navigation");
        when(worlds.worldSummary("robotics", "1.0.0")).thenReturn(summary);
        when(participants.listBySession(SESSION)).thenReturn(Collections.nCopies(3, mock(ParticipantDto.class)));

        ScreenSessionResponse response = service.getScreenSession(screen, SESSION);

        assertThat(response.session()).isSameAs(snapshot);
        assertThat(response.joinUrl()).isEqualTo("http://localhost:5173/player/join?code=ABC234");
        assertThat(response.worldTitle()).isEqualTo("Robot Navigation");
        assertThat(response.participantCount()).isEqualTo(3);
        InOrder order = inOrder(viewers, sessions);
        order.verify(viewers).requireViewer(screen, SESSION);
        order.verify(sessions).snapshot(SESSION);

        SessionViewerAccess strict = mock(SessionViewerAccess.class);
        SessionQuery untouched = mock(SessionQuery.class);
        doThrow(new ApiException(ProblemCode.FORBIDDEN, "not yours")).when(strict).requireViewer(screen, SESSION);
        DefaultScreenSessionService refusing = new DefaultScreenSessionService(untouched, strict, worlds, participants, presentations);

        assertThatThrownBy(() -> refusing.getScreenSession(screen, SESSION)).isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).code()).isEqualTo(ProblemCode.FORBIDDEN);
        verifyNoInteractions(untouched);
    }

    // red when: the snapshot carries a constant instead of what SessionPresentationService.presentation answers, or the
    // viewer check runs after the presentation is read
    @Test
    void U10_getScreenSession_carriesThePresentationOfTheService_viewerCheckStillFirst() {
        SessionSnapshot snapshot = new SessionSnapshot(SESSION, "ABC234", SessionStatus.LOBBY, 0, false, null, 0L, "robotics",
                "1.0.0", null, null, NOW.plusSeconds(7_200), 0L, 0L, NOW);
        when(sessions.snapshot(SESSION)).thenReturn(snapshot);
        when(sessions.joinUrl("ABC234")).thenReturn("http://localhost:5173/player/join?code=ABC234");
        WorldSummaryDto summary = mock(WorldSummaryDto.class);
        when(summary.title()).thenReturn("Robot Navigation");
        when(worlds.worldSummary("robotics", "1.0.0")).thenReturn(summary);
        when(participants.listBySession(SESSION)).thenReturn(Collections.emptyList());
        when(presentations.presentation(SESSION)).thenReturn(new PresentationDto(4, 9L));

        ScreenSessionResponse response = service.getScreenSession(screen, SESSION);

        assertThat(response.presentation()).isEqualTo(new PresentationDto(4, 9L));

        SessionViewerAccess strict = mock(SessionViewerAccess.class);
        SessionPresentationService untouched = mock(SessionPresentationService.class);
        doThrow(new ApiException(ProblemCode.FORBIDDEN, "not yours")).when(strict).requireViewer(screen, SESSION);
        DefaultScreenSessionService refusing = new DefaultScreenSessionService(sessions, strict, worlds, participants, untouched);

        assertThatThrownBy(() -> refusing.getScreenSession(screen, SESSION)).isInstanceOf(ApiException.class);
        verifyNoInteractions(untouched);
    }
}
