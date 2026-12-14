package ua.nure.neurorobot.models.service;

import org.springframework.stereotype.Component;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.worlds.sdk.ArchitectureSpec;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;
import ua.nure.neurorobot.worlds.sdk.WorldRuleViolationException;
import ua.nure.neurorobot.worlds.service.WorldConfigService;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

/** The rules of a world version that models need: manifest, level and the architecture check. */
@Component
class WorldRules {

    private final WorldRegistry registry;
    private final WorldConfigService config;

    /**
     * @param registry source of the adapter of a world version
     * @param config   source of the levels
     */
    WorldRules(WorldRegistry registry, WorldConfigService config) {
        this.registry = registry;
        this.config = config;
    }

    /** Manifest of a world version. */
    WorldManifest manifest(String key, String version) {
        return registry.get(key, version).manifest();
    }

    /** Level of a stage of a world version. */
    LevelDefinition level(String key, String version, int stage) {
        return config.getStageDefinition(key, version, stage);
    }

    /**
     * Asks the world whether the topology is allowed at the stage.
     *
     * @throws ApiException ARCHITECTURE_NOT_ALLOWED when the world refuses
     */
    void validateArchitecture(String key, String version, ArchitectureSpec spec, int stage) {
        try {
            registry.get(key, version).validateArchitecture(spec, stage);
        } catch (WorldRuleViolationException e) {
            throw new ApiException(ProblemCode.ARCHITECTURE_NOT_ALLOWED, e.getMessage());
        }
    }
}
