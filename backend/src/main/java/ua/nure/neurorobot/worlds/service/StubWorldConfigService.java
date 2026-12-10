package ua.nure.neurorobot.worlds.service;

import java.util.List;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.worlds.dto.WorldSummaryDto;
import ua.nure.neurorobot.worlds.dto.WorldViewDto;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.ScoringPolicy;
import ua.nure.neurorobot.worlds.sdk.UpgradeDefinition;

/**
 * Skeleton stand-in for {@link WorldConfigService} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/03-game-core-robotics} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubWorldConfigService implements WorldConfigService {

    @Override
    public LevelDefinition getStageDefinition(String worldKey, String worldVersion, int stage) {
        throw new UnsupportedOperationException("WorldConfigService.getStageDefinition is not implemented yet (feature/03-game-core-robotics)");
    }

    @Override
    public List<UpgradeDefinition> getAllowedUpgrades(String worldKey, String worldVersion, int stage) {
        return List.of();
    }

    @Override
    public ScoringPolicy getScoringPolicy(String worldKey, String worldVersion) {
        throw new UnsupportedOperationException("WorldConfigService.getScoringPolicy is not implemented yet (feature/03-game-core-robotics)");
    }

    @Override
    public long getChallengeSeed(String worldKey, String worldVersion, long sessionSeed, int stage, int attemptNo) {
        throw new UnsupportedOperationException("WorldConfigService.getChallengeSeed is not implemented yet (feature/03-game-core-robotics)");
    }

    @Override
    public WorldViewDto worldView(String worldKey, String worldVersion) {
        throw new UnsupportedOperationException("WorldConfigService.worldView is not implemented yet (feature/03-game-core-robotics)");
    }

    @Override
    public WorldSummaryDto worldSummary(String worldKey, String worldVersion) {
        throw new UnsupportedOperationException("WorldConfigService.worldSummary is not implemented yet (feature/03-game-core-robotics)");
    }
}
