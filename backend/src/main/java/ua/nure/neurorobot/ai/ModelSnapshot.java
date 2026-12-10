package ua.nure.neurorobot.ai;

import java.util.UUID;

/** One immutable model version as the engine sees it. */
public record ModelSnapshot(
        UUID id, int revision, UUID parentModelId, ModelArchitecture architecture, ModelParameters parameters, String sha256) {}
