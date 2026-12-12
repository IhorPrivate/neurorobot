package ua.nure.neurorobot.models.service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.models.dto.ModelOrigin;
import ua.nure.neurorobot.models.model.ModelVersion;
import ua.nure.neurorobot.models.repository.ModelVersionRepository;

/** Persistence of model versions with the owner check on every read. */
@Component
class ModelVersionStore {

    private final ModelVersionRepository repository;

    ModelVersionStore(ModelVersionRepository repository) {
        this.repository = repository;
    }

    /** Inserts a new version and flushes, so the foreign key of the current pointer can follow. */
    ModelVersion save(NewModelVersion v, String sha256, Instant createdAt) {
        ModelVersion e = new ModelVersion();
        e.setParticipantId(v.participantId());
        e.setParentModelId(v.parentModelId());
        e.setRevision(v.revision());
        e.setStageNo(v.stageNo());
        e.setOrigin(v.origin());
        e.setArchitecture(v.architecture());
        e.setParameters(v.parameters());
        e.setParametersSha256(sha256);
        e.setMeta(v.meta());
        e.setCreatedAt(createdAt);
        return repository.saveAndFlush(e);
    }

    /** A version of this participant; empty for an unknown or foreign id. */
    Optional<ModelVersion> find(UUID pid, UUID modelId) {
        return repository.findByIdAndParticipantId(modelId, pid);
    }

    /** Like {@link #find} but MODEL_NOT_FOUND when absent. */
    ModelVersion require(UUID pid, UUID modelId) {
        return find(pid, modelId).orElseThrow(() -> new ApiException(ProblemCode.MODEL_NOT_FOUND, "the model does not exist"));
    }

    /** Newest first, at most {@code limit} rows. */
    List<ModelVersion> history(UUID pid, int limit) {
        return repository.findByParticipantIdOrderByRevisionDesc(pid, Limit.of(limit));
    }

    /** Number of versions of the participant. */
    long count(UUID pid) {
        return repository.countByParticipantId(pid);
    }

    /** Highest revision plus one (1 for a participant without versions). */
    int nextRevision(UUID pid) {
        return repository.maxRevision(pid) + 1;
    }

    /** Sensor keys the participant bought: {@code meta.addedObservationKeys} of its own UPGRADE versions, without repeats. */
    List<String> ownedSensorKeys(UUID pid) {
        return repository.findByParticipantIdAndOrigin(pid, ModelOrigin.UPGRADE).stream()
                .flatMap(v -> ModelMapper.addedObservationKeys(v.getMeta()).stream())
                .distinct()
                .toList();
    }
}
