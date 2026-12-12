package ua.nure.neurorobot.models.service;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.infra.config.NeurorobotProperties;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.models.dto.ModelDto;
import ua.nure.neurorobot.models.dto.ModelVersionSummaryDto;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;

/** Reads of model versions for other modules; every read checks the owner. */
@Service
@Transactional(readOnly = true)
public class DefaultModelQuery implements ModelQuery {

    private final ModelVersionStore store;
    private final ParticipantDirectory directory;
    private final NeurorobotProperties properties;

    /**
     * @param store      persistence of versions
     * @param directory  source of the current-model pointer
     * @param properties platform limits
     */
    public DefaultModelQuery(ModelVersionStore store, ParticipantDirectory directory, NeurorobotProperties properties) {
        this.store = store;
        this.directory = directory;
        this.properties = properties;
    }

    @Override
    public ModelDto current(UUID participantId) {
        UUID currentId = directory.context(participantId).currentModelId();
        if (currentId == null) {
            throw new ApiException(ProblemCode.NO_MODEL, "The participant has no model yet");
        }
        return ModelMapper.toDto(store.require(participantId, currentId));
    }

    @Override
    public ModelDto get(UUID participantId, UUID modelId) {
        return ModelMapper.toDto(store.require(participantId, modelId));
    }

    @Override
    public ModelSnapshot snapshot(UUID participantId, UUID modelId) {
        return ModelMapper.toSnapshot(store.require(participantId, modelId));
    }

    @Override
    public List<ModelVersionSummaryDto> history(UUID participantId) {
        UUID currentId = directory.context(participantId).currentModelId();
        return store.history(participantId, properties.limits().maxModelVersions()).stream()
                .map(v -> ModelMapper.toSummary(v, currentId))
                .toList();
    }
}
