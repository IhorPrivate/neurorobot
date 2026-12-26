package ua.nure.neurorobot.sessions.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import ua.nure.neurorobot.sessions.dto.SessionStatus;

/** Rows U01, U02 and U06: the levels a session ran, and whether it is over. */
class SessionLevelsTest {

    // red when: levelsRun returns the stage for FINISHED
    @Test
    @DisplayName("U01 levelsRun answers the eight lines of the table of L")
    void U01_levelsRun_answersTheTableOfL() {
        assertThat(SessionLevels.levelsRun(SessionStatus.LOBBY, 0)).isEqualTo(0);
        assertThat(SessionLevels.levelsRun(SessionStatus.ACTIVE, 1)).isEqualTo(1);
        assertThat(SessionLevels.levelsRun(SessionStatus.ACTIVE, 5)).isEqualTo(5);
        assertThat(SessionLevels.levelsRun(SessionStatus.FINISHED, 2)).isEqualTo(1);
        assertThat(SessionLevels.levelsRun(SessionStatus.FINISHED, 3)).isEqualTo(2);
        assertThat(SessionLevels.levelsRun(SessionStatus.FINISHED, 6)).isEqualTo(5);
        assertThat(SessionLevels.levelsRun(SessionStatus.CANCELLED, 0)).isEqualTo(0);
        assertThat(SessionLevels.levelsRun(SessionStatus.CANCELLED, 3)).isEqualTo(3);
    }

    // red when: the requireNonNull of the status is removed
    @Test
    @DisplayName("U02 a null status is a NullPointerException that names status")
    void U02_levelsRun_nullStatus_isRefusedByName() {
        assertThatThrownBy(() -> SessionLevels.levelsRun(null, 1))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("status");
    }

    // red when: isOver forgets CANCELLED
    @ParameterizedTest
    @EnumSource(SessionStatus.class)
    @DisplayName("U06 isOver is true only for FINISHED and CANCELLED")
    void U06_isOver_isTrueOnlyForFinishedAndCancelled(SessionStatus status) {
        boolean expected = switch (status) {
            case LOBBY, ACTIVE -> false;
            case FINISHED, CANCELLED -> true;
        };

        assertThat(SessionLevels.isOver(status)).isEqualTo(expected);
    }
}
