package ua.nure.neurorobot.models.service;

import java.util.List;
import java.util.UUID;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.models.dto.ModelDto;

/** Model changes made on behalf of other modules; call inside a player command or a state mutation. */
public interface ModelCommands {

    /** Stores the result of a training job as a TRAINED version whose parent is the current model, and makes it current. */
    ModelDto appendTrained(UUID participantId, UUID trainingJobId, ModelParameters parameters);

    /** Adds inputs (SENSOR upgrade): new UPGRADE version with zero weights for the new inputs, made current. */
    ModelDto extendObservations(UUID participantId, List<String> addedObservationKeys);
}
