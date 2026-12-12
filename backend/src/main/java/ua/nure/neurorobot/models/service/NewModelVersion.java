package ua.nure.neurorobot.models.service;

import java.util.UUID;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.models.dto.ModelOrigin;

/** Everything needed to insert one {@code model_versions} row except the hash and the time. */
record NewModelVersion(UUID participantId, UUID sessionId, @Nullable UUID parentModelId, int revision, int stageNo,
                       ModelOrigin origin, ModelArchitecture architecture, ModelParameters parameters, JsonNode meta) {}
