package ua.nure.neurorobot.models.service;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.nure.neurorobot.models.service.ModelTestData.ACTIONS;
import static ua.nure.neurorobot.models.service.ModelTestData.BASE_KEYS;
import static ua.nure.neurorobot.models.service.ModelTestData.FACTORY;
import static ua.nure.neurorobot.models.service.ModelTestData.NOW;
import static ua.nure.neurorobot.models.service.ModelTestData.P;
import static ua.nure.neurorobot.models.service.ModelTestData.assertSameParameters;
import static ua.nure.neurorobot.models.service.ModelTestData.version;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.models.dto.ModelDto;
import ua.nure.neurorobot.models.dto.ModelOrigin;
import ua.nure.neurorobot.models.dto.ModelUpdatedData;
import ua.nure.neurorobot.models.dto.ModelVersionSummaryDto;
import ua.nure.neurorobot.models.model.ModelVersion;

class ModelMapperTest {

    private static final UUID MODEL_ID = UUID.fromString("00000000-0000-0000-0000-0000000000b1");
    private static final UUID PARENT_ID = UUID.fromString("00000000-0000-0000-0000-0000000000b2");
    private static final UUID SOURCE_ID = UUID.fromString("00000000-0000-0000-0000-0000000000b3");
    private static final UUID OTHER_ID = UUID.fromString("00000000-0000-0000-0000-0000000000b4");

    private static ModelVersion rollbackVersion() {
        ModelArchitecture architecture = FACTORY.architecture(BASE_KEYS, ACTIONS, List.of(3));
        ModelParameters parameters = FACTORY.initialise(architecture, 11L, 0.5);
        return version(MODEL_ID, 5, ModelOrigin.ROLLBACK, PARENT_ID, architecture, parameters,
                ModelMapper.meta(SOURCE_ID, null, null));
    }

    @Test
    @DisplayName("T17 toDto reads sourceModelId from meta; toSummary has hidden sizes [3] and current only for the pointer id; meta omits nulls; the event data has no parameters")
    void mapper_mapsEntityToDtoSummaryMetaAndEventData() {
        ModelVersion v = rollbackVersion();

        ModelDto dto = ModelMapper.toDto(v);
        assertThat(dto.id()).isEqualTo(MODEL_ID);
        assertThat(dto.revision()).isEqualTo(5);
        assertThat(dto.parentModelId()).isEqualTo(PARENT_ID);
        assertThat(dto.sourceModelId()).isEqualTo(SOURCE_ID);
        assertThat(dto.stageNo()).isEqualTo(1);
        assertThat(dto.origin()).isEqualTo(ModelOrigin.ROLLBACK);
        assertThat(dto.sha256()).isEqualTo(v.getParametersSha256());
        assertThat(dto.createdAt()).isEqualTo(NOW);
        assertSameParameters(dto.parameters(), v.getParameters());

        ModelVersionSummaryDto current = ModelMapper.toSummary(v, MODEL_ID);
        assertThat(current.hiddenLayerSizes()).containsExactly(3);
        assertThat(current.observationKeys()).containsExactlyElementsOf(BASE_KEYS);
        assertThat(current.current()).isTrue();
        assertThat(current.sourceModelId()).isEqualTo(SOURCE_ID);
        assertThat(current.parentModelId()).isEqualTo(PARENT_ID);
        assertThat(ModelMapper.toSummary(v, OTHER_ID).current()).isFalse();
        assertThat(ModelMapper.toSummary(v, null).current()).isFalse();

        JsonNode plain = ModelMapper.meta(null, null, null);
        assertThat(plain.size()).isEqualTo(1);
        assertThat(plain.get("schemaVersion").intValue()).isEqualTo(1);
        JsonNode full = ModelMapper.meta(SOURCE_ID, OTHER_ID, List.of("hazard_ahead"));
        assertThat(full.get("schemaVersion").intValue()).isEqualTo(1);
        assertThat(full.get("sourceModelId").asString()).isEqualTo(SOURCE_ID.toString());
        assertThat(full.get("trainingJobId").asString()).isEqualTo(OTHER_ID.toString());
        assertThat(full.get("addedObservationKeys").size()).isEqualTo(1);
        assertThat(full.get("addedObservationKeys").get(0).asString()).isEqualTo("hazard_ahead");
        assertThat(ModelMapper.meta(SOURCE_ID, null, null).has("trainingJobId")).isFalse();
        assertThat(ModelMapper.meta(null, null, List.of()).get("addedObservationKeys").size()).isZero();
        assertThat(ModelMapper.sourceModelId(full)).isEqualTo(SOURCE_ID);
        assertThat(ModelMapper.sourceModelId(plain)).isNull();
        assertThat(ModelMapper.sourceModelId(null)).isNull();
        assertThat(ModelMapper.sourceModelId(JsonNodeFactory.instance.objectNode().putNull("sourceModelId"))).isNull();

        ModelUpdatedData data = ModelMapper.toUpdatedData(v, 9L);
        assertThat(data.participantId()).isEqualTo(P);
        assertThat(data.stateVersion()).isEqualTo(9L);
        assertThat(data.modelId()).isEqualTo(MODEL_ID);
        assertThat(data.revision()).isEqualTo(5);
        assertThat(data.parentModelId()).isEqualTo(PARENT_ID);
        assertThat(data.origin()).isEqualTo(ModelOrigin.ROLLBACK);
        assertThat(data.hiddenLayerSizes()).containsExactly(3);
        assertThat(data.observationKeys()).containsExactlyElementsOf(BASE_KEYS);
        assertThat(Arrays.stream(ModelUpdatedData.class.getRecordComponents()).map(RecordComponent::getName))
                .doesNotContain("parameters", "weights", "biases", "architecture");

        assertThat(ModelMapper.hiddenLayerSizes(FACTORY.architecture(BASE_KEYS, ACTIONS, List.of()))).isEmpty();
        // red when sourceModelId is always null: the rollback version shows no source
    }

    @Test
    @DisplayName("T63 addedObservationKeys reads the UPGRADE meta in order; null meta, no field or a non-array field give an empty list")
    void addedObservationKeys_readsTheMetaArrayOrNothing() {
        assertThat(ModelMapper.addedObservationKeys(ModelMapper.meta(null, null, List.of("hazard_ahead", "bonus_side"))))
                .containsExactly("hazard_ahead", "bonus_side");
        assertThat(ModelMapper.addedObservationKeys(null)).isEmpty();
        assertThat(ModelMapper.addedObservationKeys(ModelMapper.meta(SOURCE_ID, null, null))).isEmpty();
        JsonNode text = JsonNodeFactory.instance.objectNode().put("addedObservationKeys", "hazard_ahead");
        assertThat(ModelMapper.addedObservationKeys(text)).isEmpty();
        // red when the field is read without the array check: a text field then gives a list of one key
    }
}
