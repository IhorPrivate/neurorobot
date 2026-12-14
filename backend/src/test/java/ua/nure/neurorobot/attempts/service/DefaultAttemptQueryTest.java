package ua.nure.neurorobot.attempts.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.attempts.dto.ActiveAttemptDto;
import ua.nure.neurorobot.attempts.dto.AttemptStatus;
import ua.nure.neurorobot.attempts.repository.AttemptRepository;
import ua.nure.neurorobot.attempts.repository.AttemptStepRepository;
import ua.nure.neurorobot.models.service.ModelQuery;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.simulation.SimulationRunner;
import ua.nure.neurorobot.worlds.service.WorldConfigService;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

/** Row T35: the query port for sync over the reader; totals of a session. */
class DefaultAttemptQueryTest {

    private final AttemptRepository attempts = mock(AttemptRepository.class);
    private final ParticipantDirectory directory = mock(ParticipantDirectory.class);
    private final AttemptReader reader = new AttemptReader(attempts, mock(AttemptStepRepository.class), mock(ModelQuery.class),
            mock(ScoreHandOver.class), directory, mock(WorldRegistry.class), mock(WorldConfigService.class),
            mock(SimulationRunner.class), JsonMapper.builder().build());
    private final DefaultAttemptQuery query = new DefaultAttemptQuery(reader);

    @Test
    @DisplayName("T35 totals: a session without participants gives zeros without a query; otherwise the sums of the projection")
    void totals_returnsZerosForAnEmptySessionAndTheProjectionOtherwise() {
        // red when an empty session returns null (the dashboard would fail) or queries with an empty id list
        UUID empty = UUID.randomUUID();
        UUID filled = UUID.randomUUID();
        UUID pupil = UUID.randomUUID();
        when(directory.idsBySession(empty)).thenReturn(List.of());
        when(directory.idsBySession(filled)).thenReturn(List.of(pupil));
        AttemptRepository.AttemptTotalsRow row = mock(AttemptRepository.AttemptTotalsRow.class);
        when(row.getTotal()).thenReturn(5L);
        when(row.getSuccessful()).thenReturn(2L);
        when(row.getCollisions()).thenReturn(3L);
        when(row.getDangerousDecisions()).thenReturn(4L);
        when(row.getOtherMistakes()).thenReturn(1L);
        when(attempts.totalsOf(List.of(pupil))).thenReturn(row);

        assertThat(query.totals(empty)).isEqualTo(new AttemptTotals(0, 0, 0, 0, 0));
        verify(attempts, never()).totalsOf(any());
        assertThat(query.totals(filled)).isEqualTo(new AttemptTotals(5, 2, 3, 4, 1));
    }

    @Test
    @DisplayName("T66 active and list delegate to the reader")
    void activeAndList_delegateToTheReader() {
        // red when active answers empty for a RUNNING row
        UUID pupil = UUID.randomUUID();
        var running = AttemptTestData.attempt(UUID.randomUUID(), pupil, 1, 1);
        running.setModelId(UUID.randomUUID());
        when(attempts.findByParticipantIdAndStatus(pupil, AttemptStatus.RUNNING)).thenReturn(Optional.of(running));
        when(attempts.findByParticipantIdOrderByStageNoAscAttemptNoAsc(pupil)).thenReturn(List.of());

        Optional<ActiveAttemptDto> active = query.active(pupil);

        assertThat(active).isPresent();
        assertThat(active.get().id()).isEqualTo(running.getId());
        assertThat(query.list(pupil, null)).isEmpty();
    }
}
