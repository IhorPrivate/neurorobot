package ua.nure.neurorobot.sessions.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.sessions.repository.GameSessionRepository;

/** Rows U27, U38 and T29 (feature 12): the leaderboard facts of game_sessions. */
class DefaultSessionLeaderboardStoreTest {

    private static final UUID SESSION = UUID.fromString("00000000-0000-0000-0000-0000000000b1");

    private final GameSessionRepository sessions = mock(GameSessionRepository.class);
    private final DefaultSessionLeaderboardStore store = new DefaultSessionLeaderboardStore(sessions);

    // red when: the count of changed rows is ignored (a second store, or a store for a session that is not FINISHED,
    // passes silently), or a successful store throws
    @Test
    void U27_storeFinalLeaderboard_zeroRowsUpdated_isAnIllegalState() {
        when(sessions.storeFinalLeaderboard(SESSION, "{\"t\":1}")).thenReturn(1);
        store.storeFinalLeaderboard(SESSION, "{\"t\":1}");
        verify(sessions).storeFinalLeaderboard(SESSION, "{\"t\":1}");

        when(sessions.storeFinalLeaderboard(SESSION, "{\"t\":2}")).thenReturn(0);
        assertThatThrownBy(() -> store.storeFinalLeaderboard(SESSION, "{\"t\":2}"))
                .isInstanceOf(IllegalStateException.class);

        when(sessions.findFinalLeaderboard(SESSION)).thenReturn(Optional.of("{\"t\": 1}"));
        assertThat(store.finalLeaderboard(SESSION)).contains("{\"t\": 1}");
    }

    // red when: an increment that changed no row (unknown session) returns a version instead of SESSION_NOT_FOUND, the
    // version is not read after the increment, or a vanished row is not reported
    @Test
    void U38_nextLeaderboardVersion_incrementsThenReads_unknownSessionIsNotFound() {
        when(sessions.incrementLeaderboardVersion(SESSION)).thenReturn(1);
        when(sessions.findLeaderboardVersionById(SESSION)).thenReturn(Optional.of(4L));
        assertThat(store.nextLeaderboardVersion(SESSION)).isEqualTo(4L);

        UUID unknown = UUID.randomUUID();
        when(sessions.incrementLeaderboardVersion(unknown)).thenReturn(0);
        assertThatThrownBy(() -> store.nextLeaderboardVersion(unknown))
                .isInstanceOf(ApiException.class).extracting(e -> ((ApiException) e).code()).isEqualTo(ProblemCode.SESSION_NOT_FOUND);

        UUID vanished = UUID.randomUUID();
        when(sessions.incrementLeaderboardVersion(vanished)).thenReturn(1);
        when(sessions.findLeaderboardVersionById(vanished)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> store.nextLeaderboardVersion(vanished))
                .isInstanceOf(ApiException.class).extracting(e -> ((ApiException) e).code()).isEqualTo(ProblemCode.SESSION_NOT_FOUND);
    }

    // red when the current version is read by incrementing it (nextLeaderboardVersion), or an unknown session is not reported
    @Test
    void T29_leaderboardVersion_returnsTheStoredValueWithoutIncrementing_unknownSessionIsNotFound() {
        when(sessions.findLeaderboardVersionById(SESSION)).thenReturn(Optional.of(6L));
        assertThat(store.leaderboardVersion(SESSION)).isEqualTo(6L);
        verify(sessions, never()).incrementLeaderboardVersion(SESSION);

        UUID unknown = UUID.randomUUID();
        when(sessions.findLeaderboardVersionById(unknown)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> store.leaderboardVersion(unknown))
                .isInstanceOf(ApiException.class).extracting(e -> ((ApiException) e).code()).isEqualTo(ProblemCode.SESSION_NOT_FOUND);
    }
}
