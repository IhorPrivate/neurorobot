package ua.nure.neurorobot.models.dto;

import java.util.List;
import java.util.UUID;

/**
 * Payload of the realtime event {@code model.updated}. Never carries weights or biases: the client reads
 * them with {@code GET /player/model}.
 *
 * @param participantId    owner of the model
 * @param stateVersion     participant state version after the change
 * @param modelId          the new current model version
 * @param revision         its revision
 * @param parentModelId    the model that was current before; null for INITIAL
 * @param origin           how the version was created
 * @param stageNo          stage at which it was created
 * @param hiddenLayerSizes neurons per hidden layer
 * @param observationKeys  inputs the model reads
 */
public record ModelUpdatedData(
        UUID participantId,
        long stateVersion,
        UUID modelId,
        int revision,
        UUID parentModelId,
        ModelOrigin origin,
        int stageNo,
        List<Integer> hiddenLayerSizes,
        List<String> observationKeys) {
}
