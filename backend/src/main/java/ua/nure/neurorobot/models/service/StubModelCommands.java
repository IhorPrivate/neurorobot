package ua.nure.neurorobot.models.service;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.models.dto.ModelDto;

/**
 * Skeleton stand-in for {@link ModelCommands} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/08-models} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubModelCommands implements ModelCommands {

    @Override
    public ModelDto appendTrained(UUID participantId, UUID trainingJobId, ModelParameters parameters) {
        throw new UnsupportedOperationException("ModelCommands.appendTrained is not implemented yet (feature/08-models)");
    }

    @Override
    public ModelDto extendObservations(UUID participantId, List<String> addedObservationKeys) {
        throw new UnsupportedOperationException("ModelCommands.extendObservations is not implemented yet (feature/08-models)");
    }
}
