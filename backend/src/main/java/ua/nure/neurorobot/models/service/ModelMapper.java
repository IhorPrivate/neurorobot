package ua.nure.neurorobot.models.service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;
import ua.nure.neurorobot.ai.LayerKind;
import ua.nure.neurorobot.ai.LayerSpec;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.models.dto.ModelDto;
import ua.nure.neurorobot.models.dto.ModelUpdatedData;
import ua.nure.neurorobot.models.dto.ModelVersionSummaryDto;
import ua.nure.neurorobot.models.model.ModelVersion;

/** Maps the entity {@link ModelVersion} to DTOs, snapshots and event data; the entity never leaves the service layer. */
final class ModelMapper {

    private ModelMapper() {
    }

    /** The full version for REST. */
    static ModelDto toDto(ModelVersion v) {
        return new ModelDto(v.getId(), v.getRevision(), v.getParentModelId(), sourceModelId(v.getMeta()), v.getStageNo(),
                v.getOrigin(), v.getArchitecture(), v.getParameters(), v.getParametersSha256(), v.getCreatedAt());
    }

    /** The version as the engine sees it. */
    static ModelSnapshot toSnapshot(ModelVersion v) {
        return new ModelSnapshot(v.getId(), v.getRevision(), v.getParentModelId(), v.getArchitecture(),
                v.getParameters(), v.getParametersSha256());
    }

    /** One row of the history; {@code current} is true when the id equals {@code currentId}. */
    static ModelVersionSummaryDto toSummary(ModelVersion v, @Nullable UUID currentId) {
        ModelArchitecture a = v.getArchitecture();
        return new ModelVersionSummaryDto(v.getId(), v.getRevision(), v.getParentModelId(), sourceModelId(v.getMeta()),
                v.getStageNo(), v.getOrigin(), hiddenLayerSizes(a), List.copyOf(a.observationKeys()),
                v.getId().equals(currentId), v.getCreatedAt());
    }

    /** Data of the {@code model.updated} event. */
    static ModelUpdatedData toUpdatedData(ModelVersion v, long stateVersion) {
        return new ModelUpdatedData(v.getParticipantId(), stateVersion, v.getId(), v.getRevision(),
                v.getParentModelId(), v.getOrigin(), v.getStageNo(), hiddenLayerSizes(v.getArchitecture()),
                List.copyOf(v.getArchitecture().observationKeys()));
    }

    /** Units of the DENSE layers, in order. */
    static List<Integer> hiddenLayerSizes(ModelArchitecture a) {
        List<Integer> sizes = new ArrayList<>();
        for (LayerSpec layer : a.layers()) {
            if (layer.kind() == LayerKind.DENSE) {
                sizes.add(layer.units());
            }
        }
        return List.copyOf(sizes);
    }

    /** The {@code meta} column: {@code schemaVersion: 1} plus the fields that are not null. */
    static JsonNode meta(@Nullable UUID sourceModelId, @Nullable UUID trainingJobId, @Nullable List<String> addedKeys) {
        ObjectNode node = JsonNodeFactory.instance.objectNode();
        node.put("schemaVersion", 1);
        if (sourceModelId != null) {
            node.put("sourceModelId", sourceModelId.toString());
        }
        if (trainingJobId != null) {
            node.put("trainingJobId", trainingJobId.toString());
        }
        if (addedKeys != null) {
            ArrayNode array = node.putArray("addedObservationKeys");
            for (String key : addedKeys) {
                array.add(key);
            }
        }
        return node;
    }

    /** {@code meta.sourceModelId}, or null when absent. */
    static @Nullable UUID sourceModelId(@Nullable JsonNode meta) {
        if (meta == null) {
            return null;
        }
        JsonNode n = meta.get("sourceModelId");
        if (n == null || n.isNull()) {
            return null;
        }
        return UUID.fromString(n.asString());
    }

    /** {@code meta.addedObservationKeys}, or an empty list when absent. */
    static List<String> addedObservationKeys(@Nullable JsonNode meta) {
        JsonNode n = meta == null ? null : meta.get("addedObservationKeys");
        if (n == null || !n.isArray()) {
            return List.of();
        }
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < n.size(); i++) {
            keys.add(n.get(i).asString());
        }
        return List.copyOf(keys);
    }
}
