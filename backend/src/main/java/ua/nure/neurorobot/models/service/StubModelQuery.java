package ua.nure.neurorobot.models.service;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.models.dto.ModelDto;
import ua.nure.neurorobot.models.dto.ModelVersionSummaryDto;

/**
 * Skeleton stand-in for {@link ModelQuery} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/08-models} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubModelQuery implements ModelQuery {

    @Override
    public ModelDto current(UUID participantId) {
        throw new UnsupportedOperationException("ModelQuery.current is not implemented yet (feature/08-models)");
    }

    @Override
    public ModelDto get(UUID participantId, UUID modelId) {
        throw new UnsupportedOperationException("ModelQuery.get is not implemented yet (feature/08-models)");
    }

    @Override
    public ModelSnapshot snapshot(UUID participantId, UUID modelId) {
        throw new UnsupportedOperationException("ModelQuery.snapshot is not implemented yet (feature/08-models)");
    }

    @Override
    public List<ModelVersionSummaryDto> history(UUID participantId) {
        return List.of();
    }
}
