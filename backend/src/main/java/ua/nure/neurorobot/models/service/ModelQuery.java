package ua.nure.neurorobot.models.service;

import java.util.List;
import java.util.UUID;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.models.dto.ModelDto;
import ua.nure.neurorobot.models.dto.ModelVersionSummaryDto;

/** Read access to model versions for other modules. Every method checks that the model belongs to the participant. */
public interface ModelQuery {

    /** Current model. @throws ua.nure.neurorobot.infra.error.ApiException NO_MODEL */
    ModelDto current(UUID participantId);

    /** One version. @throws ua.nure.neurorobot.infra.error.ApiException MODEL_NOT_FOUND */
    ModelDto get(UUID participantId, UUID modelId);

    /** One version in engine form, for simulation and training. */
    ModelSnapshot snapshot(UUID participantId, UUID modelId);

    /** History, newest first. */
    List<ModelVersionSummaryDto> history(UUID participantId);
}
