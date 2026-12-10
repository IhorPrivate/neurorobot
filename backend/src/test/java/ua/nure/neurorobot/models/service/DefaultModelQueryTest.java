package ua.nure.neurorobot.models.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static ua.nure.neurorobot.models.service.ModelTestData.P;
import static ua.nure.neurorobot.models.service.ModelTestData.assertCode;
import static ua.nure.neurorobot.models.service.ModelTestData.assertSameParameters;
import static ua.nure.neurorobot.models.service.ModelTestData.directArchitecture;
import static ua.nure.neurorobot.models.service.ModelTestData.referenceDirect;
import static ua.nure.neurorobot.models.service.ModelTestData.unlockedContext;
import static ua.nure.neurorobot.models.service.ModelTestData.version;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.models.dto.ModelDto;
import ua.nure.neurorobot.models.dto.ModelOrigin;
import ua.nure.neurorobot.models.dto.ModelVersionSummaryDto;
import ua.nure.neurorobot.models.model.ModelVersion;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;

class DefaultModelQueryTest {

    private static final UUID CUR = UUID.fromString("00000000-0000-0000-0000-0000000000c1");
    private static final UUID V2 = UUID.fromString("00000000-0000-0000-0000-0000000000c2");
    private static final UUID V1 = UUID.fromString("00000000-0000-0000-0000-0000000000c3");
    private static final UUID FOREIGN = UUID.fromString("00000000-0000-0000-0000-0000000000c9");

    private final ModelVersionStore store = mock(ModelVersionStore.class);
    private final ParticipantDirectory directory = mock(ParticipantDirectory.class);
    private final DefaultModelQuery query = new DefaultModelQuery(store, directory, ModelTestData.properties(3));

    private final ModelVersion first = version(V1, 1, ModelOrigin.INITIAL, null, directArchitecture(), referenceDirect(), null);
    private final ModelVersion second = version(V2, 2, ModelOrigin.ARCHITECTURE, V1, directArchitecture(), referenceDirect(), null);
    private final ModelVersion third = version(CUR, 3, ModelOrigin.MANUAL_WEIGHTS, V2, directArchitecture(), referenceDirect(), null);

    @Test
    @DisplayName("T42 current follows the pointer; no pointer gives NO_MODEL; a foreign get gives MODEL_NOT_FOUND; history is limited by the properties")
    void query_currentGetSnapshotAndHistory_checkOwnerAndLimit() {
        when(directory.context(P)).thenReturn(unlockedContext(CUR, 2));
        when(store.require(P, CUR)).thenReturn(third);
        when(store.require(P, V2)).thenReturn(second);
        when(store.require(P, FOREIGN)).thenThrow(new ApiException(ProblemCode.MODEL_NOT_FOUND, "no such model"));
        when(store.history(P, 3)).thenReturn(List.of(third, second, first));

        ModelDto current = query.current(P);
        assertThat(current.id()).isEqualTo(CUR);
        assertThat(current.revision()).isEqualTo(3);
        assertThat(query.get(P, V2).id()).isEqualTo(V2);
        assertCode(() -> query.get(P, FOREIGN), ProblemCode.MODEL_NOT_FOUND);

        ModelSnapshot snapshot = query.snapshot(P, V2);
        assertThat(snapshot.id()).isEqualTo(V2);
        assertThat(snapshot.revision()).isEqualTo(2);
        assertThat(snapshot.parentModelId()).isEqualTo(V1);
        assertThat(snapshot.architecture()).usingRecursiveComparison().isEqualTo(directArchitecture());
        assertSameParameters(snapshot.parameters(), referenceDirect());
        assertThat(snapshot.sha256()).isEqualTo(second.getParametersSha256());

        List<ModelVersionSummaryDto> history = query.history(P);
        assertThat(history).extracting(ModelVersionSummaryDto::revision).containsExactly(3, 2, 1);
        assertThat(history).extracting(ModelVersionSummaryDto::current).containsExactly(true, false, false);

        when(directory.context(P)).thenReturn(unlockedContext(null, 2));
        assertCode(() -> query.current(P), ProblemCode.NO_MODEL);
        assertThat(query.history(P)).extracting(ModelVersionSummaryDto::current).containsOnly(false);
        // red when the history limit is a constant (50) and not the property: the store is asked for 50 and answers nothing
    }
}
