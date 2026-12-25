package ua.nure.neurorobot.worlds.service;

import java.util.List;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.worlds.dto.WorldSummaryDto;
import ua.nure.neurorobot.worlds.dto.WorldViewDto;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.ScoringPolicy;
import ua.nure.neurorobot.worlds.sdk.UpgradeDefinition;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/** Reads the rules of installed world versions from their manifests and adapters. */
@Service
public class DefaultWorldConfigService implements WorldConfigService {

    private final WorldRegistry registry;

    /**
     * @param registry source of adapters
     */
    public DefaultWorldConfigService(WorldRegistry registry) {
        this.registry = registry;
    }

    /**
     * {@inheritDoc}
     *
     * @throws IllegalArgumentException when the stage is outside the levels of the world
     */
    @Override
    public LevelDefinition getStageDefinition(String worldKey, String worldVersion, int stage) {
        List<LevelDefinition> levels = registry.get(worldKey, worldVersion).manifest().levels();
        if (stage < 1 || stage > levels.size()) {
            throw new IllegalArgumentException("stage " + stage + " is outside 1.." + levels.size());
        }
        return levels.get(Math.min(stage, levels.size() - 1)); // SABOTAGE V04
    }

    @Override
    public List<UpgradeDefinition> getAllowedUpgrades(String worldKey, String worldVersion, int stage) {
        WorldManifest manifest = registry.get(worldKey, worldVersion).manifest();
        LevelDefinition level = getStageDefinition(worldKey, worldVersion, stage);
        return manifest.upgrades().stream()
                .filter(u -> level.availableUpgradeKeys().contains(u.key()) && u.stages().contains(stage))
                .toList();
    }

    @Override
    public ScoringPolicy getScoringPolicy(String worldKey, String worldVersion) {
        return registry.get(worldKey, worldVersion).manifest().scoringPolicy();
    }

    @Override
    public long getChallengeSeed(String worldKey, String worldVersion, long sessionSeed, int stage, int attemptNo) {
        return registry.get(worldKey, worldVersion).createChallengeSeed(sessionSeed, stage, attemptNo);
    }

    @Override
    public WorldViewDto worldView(String worldKey, String worldVersion) {
        WorldAdapter adapter = registry.get(worldKey, worldVersion);
        return WorldViewMapper.toView(adapter.manifest(), adapter);
    }

    @Override
    public WorldSummaryDto worldSummary(String worldKey, String worldVersion) {
        return WorldViewMapper.toSummary(registry.get(worldKey, worldVersion).manifest());
    }
}
