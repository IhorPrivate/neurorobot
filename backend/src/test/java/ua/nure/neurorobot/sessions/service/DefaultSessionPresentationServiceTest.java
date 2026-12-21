package ua.nure.neurorobot.sessions.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.realtime.service.Audience;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;
import ua.nure.neurorobot.sessions.dto.PresentationCommandRequest;
import ua.nure.neurorobot.sessions.dto.PresentationDto;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.model.GameSession;
import ua.nure.neurorobot.sessions.repository.GameSessionRepository;

/** Rows U01 to U09: the presentation command and the presentation read of a session, over mocked repository and publisher. */
class DefaultSessionPresentationServiceTest {

    private static final UUID ADMIN = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID OTHER_ADMIN = UUID.fromString("00000000-0000-0000-0000-0000000000a2");
    private static final UUID SESSION = UUID.fromString("00000000-0000-0000-0000-0000000000b1");
    private static final UUID STORED = UUID.fromString("00000000-0000-0000-0000-0000000000c1");

    private final GameSessionRepository sessions = mock(GameSessionRepository.class);
    private final RealtimePublisher realtime = mock(RealtimePublisher.class);
    private final DefaultSessionPresentationService service = new DefaultSessionPresentationService(sessions, realtime);

    private static GameSession session(SessionStatus status, Integer slide, long version, UUID commandId, long stateVersion) {
        GameSession s = new GameSession();
        ReflectionTestUtils.setField(s, "id", SESSION);
        s.setAdminId(ADMIN);
        s.setStatus(status);
        s.setStateVersion(stateVersion);
        s.setPresentationSlide(slide);
        s.setPresentationVersion(version);
        s.setPresentationCommandId(commandId);
        return s;
    }

    private GameSession held(GameSession s) {
        when(sessions.findForUpdate(SESSION)).thenReturn(Optional.of(s));
        return s;
    }

    private static PresentationCommandRequest request(UUID commandId, long expected, Integer slide) {
        return new PresentationCommandRequest(commandId, expected, slide);
    }

    private static ApiException thrown(ThrowingCallable call) {
        Throwable failure = catchThrowable(call);
        assertThat(failure).isInstanceOf(ApiException.class);
        return (ApiException) failure;
    }

    private void assertUntouched() {
        verify(sessions, never()).saveAndFlush(any());
        verifyNoInteractions(realtime);
    }

    // red when: presentationVersion is not incremented, the slide or the command id is not stored, nothing is saved,
    // or the outcome is flagged as a replay
    @Test
    void U01_setPresentation_acceptedCommand_setsSlideAddsOneToVersionKeepsCommandId_andSaves() {
        UUID commandId = UUID.randomUUID();
        GameSession s = held(session(SessionStatus.ACTIVE, null, 0, null, 4));

        PresentationOutcome outcome = service.setPresentation(ADMIN, SESSION, request(commandId, 0, 3));

        assertThat(outcome.replayed()).isFalse();
        assertThat(outcome.presentation()).isEqualTo(new PresentationDto(3, 1L));
        assertThat(s.getPresentationSlide()).isEqualTo(3);
        assertThat(s.getPresentationVersion()).isEqualTo(1L);
        assertThat(s.getPresentationCommandId()).isEqualTo(commandId);
        assertThat(s.getStateVersion()).isEqualTo(4L);
        verify(sessions).saveAndFlush(s);
    }

    // red when: the event data is built before the version increment (old version), the audience is not exactly SCREEN,
    // a participant is addressed, or the type is not presentation.updated
    @Test
    void U02_setPresentation_acceptedCommand_publishesOneScreenMessageWithTheNewPresentation() {
        held(session(SessionStatus.LOBBY, null, 0, null, 0));

        PresentationOutcome outcome = service.setPresentation(ADMIN, SESSION, request(UUID.randomUUID(), 0, 3));

        ArgumentCaptor<RealtimeMessage> message = ArgumentCaptor.forClass(RealtimeMessage.class);
        verify(realtime).publishAfterCommit(message.capture());
        RealtimeMessage sent = message.getValue();
        assertThat(sent.sessionId()).isEqualTo(SESSION);
        assertThat(sent.audiences()).isEqualTo(Set.of(Audience.SCREEN));
        assertThat(sent.participantId()).isNull();
        assertThat(sent.type()).isEqualTo("presentation.updated");
        assertThat(sent.data()).isEqualTo(new PresentationDto(3, 1L)).isEqualTo(outcome.presentation());
    }

    // red when: a request without a slide keeps the old slide instead of clearing it
    @Test
    void U03_setPresentation_nullSlide_takesThePresentationOff_versionPlusOne_messageWithNullSlide() {
        GameSession s = held(session(SessionStatus.ACTIVE, 5, 4, STORED, 0));

        PresentationOutcome outcome = service.setPresentation(ADMIN, SESSION, request(UUID.randomUUID(), 4, null));

        assertThat(outcome.presentation()).isEqualTo(new PresentationDto(null, 5L));
        assertThat(s.getPresentationSlide()).isNull();
        assertThat(s.getPresentationVersion()).isEqualTo(5L);
        ArgumentCaptor<RealtimeMessage> message = ArgumentCaptor.forClass(RealtimeMessage.class);
        verify(realtime).publishAfterCommit(message.capture());
        assertThat(message.getValue().data()).isEqualTo(new PresentationDto(null, 5L));
    }

    // red when: the replay answers replayed = false, saves or publishes again, is refused for a FINISHED session, or answers the
    // stored slide of a FINISHED or CANCELLED session instead of null
    @Test
    void U04_setPresentation_storedCommandIdSameSlideAndExpectedVersionMinusOne_replaysStoredValues_alsoWhenFinished() {
        for (SessionStatus status : new SessionStatus[] {SessionStatus.ACTIVE, SessionStatus.FINISHED, SessionStatus.CANCELLED}) {
            held(session(status, 3, 1, STORED, 0));

            PresentationOutcome outcome = service.setPresentation(ADMIN, SESSION, request(STORED, 0, 3));

            Integer shown = status == SessionStatus.ACTIVE ? 3 : null;
            assertThat(outcome.replayed()).as(status.name()).isTrue();
            assertThat(outcome.presentation()).as(status.name()).isEqualTo(new PresentationDto(shown, 1L));
        }
        assertUntouched();
    }

    // red when: only the command ids are compared (another slide or another expected version is replayed or applied)
    @Test
    void U05_setPresentation_storedCommandIdWithAnotherSlideOrExpectedVersion_isCommandIdReused_nothingSaved() {
        held(session(SessionStatus.ACTIVE, 3, 1, STORED, 0));

        ApiException otherSlide = thrown(() -> service.setPresentation(ADMIN, SESSION, request(STORED, 0, 4)));
        ApiException otherVersion = thrown(() -> service.setPresentation(ADMIN, SESSION, request(STORED, 1, 3)));

        assertThat(otherSlide.code()).isEqualTo(ProblemCode.COMMAND_ID_REUSED);
        assertThat(otherVersion.code()).isEqualTo(ProblemCode.COMMAND_ID_REUSED);
        assertUntouched();
    }

    // red when: the expected version is compared with the session's state_version instead of the presentation version, or
    // the status guard runs before the version check, or the conflict carries another counter
    @Test
    void U06_setPresentation_staleExpectedVersionEqualToStateVersion_isConflictWithPresentationVersion_beforeStatusGuard() {
        held(session(SessionStatus.FINISHED, 2, 2, STORED, 7));
        ApiException onFinished = thrown(() -> service.setPresentation(ADMIN, SESSION, request(UUID.randomUUID(), 7, 1)));
        held(session(SessionStatus.ACTIVE, 2, 2, STORED, 7));
        ApiException onActive = thrown(() -> service.setPresentation(ADMIN, SESSION, request(UUID.randomUUID(), 7, 1)));

        assertThat(onFinished.code()).isEqualTo(ProblemCode.STATE_VERSION_CONFLICT);
        assertThat(onFinished.currentStateVersion()).isEqualTo(2L);
        assertThat(onActive.code()).isEqualTo(ProblemCode.STATE_VERSION_CONFLICT);
        assertThat(onActive.currentStateVersion()).isEqualTo(2L);
        assertUntouched();
    }

    // red when: the status guard is removed (a FINISHED or CANCELLED session accepts the command)
    @Test
    void U07_setPresentation_finishedOrCancelledSession_isSessionFinished_nothingSaved() {
        for (SessionStatus status : new SessionStatus[] {SessionStatus.FINISHED, SessionStatus.CANCELLED}) {
            held(session(status, null, 0, null, 3));

            ApiException refused = thrown(() -> service.setPresentation(ADMIN, SESSION, request(UUID.randomUUID(), 0, 1)));

            assertThat(refused.code()).as(status.name()).isEqualTo(ProblemCode.SESSION_FINISHED);
        }
        assertUntouched();
    }

    // red when: the owner check is removed or moved behind the replay or the version check, or an unknown id is not SESSION_NOT_FOUND
    @Test
    void U08_setPresentation_unknownSession_notFound_anotherAdmin_forbiddenBeforeReplayAndVersion() {
        when(sessions.findForUpdate(SESSION)).thenReturn(Optional.empty());
        ApiException unknown = thrown(() -> service.setPresentation(ADMIN, SESSION, request(UUID.randomUUID(), 0, 1)));
        held(session(SessionStatus.ACTIVE, 3, 1, STORED, 0));
        ApiException replayOfAnother = thrown(() -> service.setPresentation(OTHER_ADMIN, SESSION, request(STORED, 0, 3)));
        ApiException staleOfAnother = thrown(() -> service.setPresentation(OTHER_ADMIN, SESSION, request(UUID.randomUUID(), 9, 3)));

        assertThat(unknown.code()).isEqualTo(ProblemCode.SESSION_NOT_FOUND);
        assertThat(replayOfAnother.code()).isEqualTo(ProblemCode.FORBIDDEN);
        assertThat(staleOfAnother.code()).isEqualTo(ProblemCode.FORBIDDEN);
        assertUntouched();
    }

    // red when: presentation() answers the stored slide whatever the status, or the version is cleared with the slide
    @Test
    void U09_presentation_storedSlideForLobbyAndActive_nullSlideForFinishedAndCancelled_notFoundForNone() {
        when(sessions.findById(SESSION)).thenReturn(Optional.of(session(SessionStatus.LOBBY, 2, 6, STORED, 0)));
        PresentationDto lobby = service.presentation(SESSION);
        when(sessions.findById(SESSION)).thenReturn(Optional.of(session(SessionStatus.ACTIVE, 2, 6, STORED, 0)));
        PresentationDto active = service.presentation(SESSION);
        when(sessions.findById(SESSION)).thenReturn(Optional.of(session(SessionStatus.FINISHED, 2, 6, STORED, 0)));
        PresentationDto finished = service.presentation(SESSION);
        when(sessions.findById(SESSION)).thenReturn(Optional.of(session(SessionStatus.CANCELLED, 2, 6, STORED, 0)));
        PresentationDto cancelled = service.presentation(SESSION);
        when(sessions.findById(SESSION)).thenReturn(Optional.empty());
        ApiException none = thrown(() -> service.presentation(SESSION));

        assertThat(lobby).isEqualTo(new PresentationDto(2, 6L));
        assertThat(active).isEqualTo(new PresentationDto(2, 6L));
        assertThat(finished).isEqualTo(new PresentationDto(null, 6L));
        assertThat(cancelled).isEqualTo(new PresentationDto(null, 6L));
        assertThat(none.code()).isEqualTo(ProblemCode.SESSION_NOT_FOUND);
    }

    // red when: ownedPresentation answers a constant instead of the stored slide and version
    @Test
    void U11_ownedPresentation_owner_getsStoredSlideAndVersion_forLobbyAndActive() {
        when(sessions.findById(SESSION)).thenReturn(Optional.of(session(SessionStatus.LOBBY, 2, 6, STORED, 0)));
        PresentationDto lobby = service.ownedPresentation(ADMIN, SESSION);
        when(sessions.findById(SESSION)).thenReturn(Optional.of(session(SessionStatus.ACTIVE, 7, 8, STORED, 0)));
        PresentationDto active = service.ownedPresentation(ADMIN, SESSION);

        assertThat(lobby).isEqualTo(new PresentationDto(2, 6L));
        assertThat(active).isEqualTo(new PresentationDto(7, 8L));
    }

    // red when: the owner check is removed from ownedPresentation, or it runs before the lookup
    @Test
    void U12_ownedPresentation_unknownSessionIsNotFound_anotherAdminIsForbidden() {
        when(sessions.findById(SESSION)).thenReturn(Optional.empty());
        ApiException unknown = thrown(() -> service.ownedPresentation(ADMIN, SESSION));
        when(sessions.findById(SESSION)).thenReturn(Optional.of(session(SessionStatus.ACTIVE, 2, 6, STORED, 0)));
        ApiException foreign = thrown(() -> service.ownedPresentation(OTHER_ADMIN, SESSION));

        assertThat(unknown.code()).isEqualTo(ProblemCode.SESSION_NOT_FOUND);
        assertThat(foreign.code()).isEqualTo(ProblemCode.FORBIDDEN);
    }

    // red when: the shared status rule is not applied to the owner's read (a finished or cancelled session shows its slide)
    @Test
    void U13_ownedPresentation_finishedAndCancelled_nullSlideStoredVersion() {
        when(sessions.findById(SESSION)).thenReturn(Optional.of(session(SessionStatus.FINISHED, 2, 6, STORED, 0)));
        PresentationDto finished = service.ownedPresentation(ADMIN, SESSION);
        when(sessions.findById(SESSION)).thenReturn(Optional.of(session(SessionStatus.CANCELLED, 2, 6, STORED, 0)));
        PresentationDto cancelled = service.ownedPresentation(ADMIN, SESSION);

        assertThat(finished).isEqualTo(new PresentationDto(null, 6L));
        assertThat(cancelled).isEqualTo(new PresentationDto(null, 6L));
    }
}
