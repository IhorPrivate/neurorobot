package ua.nure.neurorobot.models.service;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.models.dto.ArchitectureRequest;
import ua.nure.neurorobot.models.dto.DecisionTraceResponse;
import ua.nure.neurorobot.models.dto.ModelCommandResponse;
import ua.nure.neurorobot.models.dto.ModelDiffResponse;
import ua.nure.neurorobot.models.dto.ModelDto;
import ua.nure.neurorobot.models.dto.ModelHistoryResponse;
import ua.nure.neurorobot.models.dto.RollbackRequest;
import ua.nure.neurorobot.models.dto.WeightsPatchRequest;
import ua.nure.neurorobot.participants.service.CommandOutcome;

/**
 * Skeleton stand-in for {@link ModelService} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/08-models} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubModelService implements ModelService {

    @Override
    public ModelDto getCurrentModel(UUID participantId, UUID modelId) {
        throw new UnsupportedOperationException("ModelService.getCurrentModel is not implemented yet (feature/08-models)");
    }

    @Override
    public ModelHistoryResponse listModelVersions(UUID participantId) {
        throw new UnsupportedOperationException("ModelService.listModelVersions is not implemented yet (feature/08-models)");
    }

    @Override
    public CommandOutcome<ModelCommandResponse> changeArchitecture(UUID participantId, ArchitectureRequest request) {
        throw new UnsupportedOperationException("ModelService.changeArchitecture is not implemented yet (feature/08-models)");
    }

    @Override
    public CommandOutcome<ModelCommandResponse> patchWeights(UUID participantId, WeightsPatchRequest request) {
        throw new UnsupportedOperationException("ModelService.patchWeights is not implemented yet (feature/08-models)");
    }

    @Override
    public CommandOutcome<ModelCommandResponse> rollbackModel(UUID participantId, RollbackRequest request) {
        throw new UnsupportedOperationException("ModelService.rollbackModel is not implemented yet (feature/08-models)");
    }

    @Override
    public ModelDiffResponse getModelDiff(UUID participantId, UUID from, UUID to) {
        throw new UnsupportedOperationException("ModelService.getModelDiff is not implemented yet (feature/08-models)");
    }

    @Override
    public DecisionTraceResponse getDecisionTrace(UUID participantId, UUID modelId, List<Double> observation, UUID attemptId, Integer stepNo) {
        throw new UnsupportedOperationException("ModelService.getDecisionTrace is not implemented yet (feature/08-models)");
    }

    @Override
    public ModelDto inspectModel(UUID adminId, UUID sessionId, UUID participantId, UUID modelId) {
        throw new UnsupportedOperationException("ModelService.inspectModel is not implemented yet (feature/08-models)");
    }

    @Override
    public ModelHistoryResponse inspectModelVersions(UUID adminId, UUID sessionId, UUID participantId) {
        throw new UnsupportedOperationException("ModelService.inspectModelVersions is not implemented yet (feature/08-models)");
    }

    @Override
    public ModelDiffResponse inspectModelDiff(UUID adminId, UUID sessionId, UUID participantId, UUID from, UUID to) {
        throw new UnsupportedOperationException("ModelService.inspectModelDiff is not implemented yet (feature/08-models)");
    }

    @Override
    public DecisionTraceResponse inspectDecisionTrace(UUID adminId, UUID sessionId, UUID participantId, UUID modelId, List<Double> observation, UUID attemptId, Integer stepNo) {
        throw new UnsupportedOperationException("ModelService.inspectDecisionTrace is not implemented yet (feature/08-models)");
    }
}
