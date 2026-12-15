package ua.nure.neurorobot.worlds.service;

import java.util.List;
import ua.nure.neurorobot.worlds.dto.WorldSummaryDto;
import ua.nure.neurorobot.worlds.dto.WorldViewDto;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.ScoringPolicy;
import ua.nure.neurorobot.worlds.sdk.UpgradeDefinition;

/** Rules of a world version, read by the game modules. */
public interface WorldConfigService {

    /** Level of a stage. */
    LevelDefinition getStageDefinition(String worldKey, String worldVersion, int stage);

    /** Shop items sold at a stage. */
    List<UpgradeDefinition> getAllowedUpgrades(String worldKey, String worldVersion, int stage);

    /** Scoring coefficients. */
    ScoringPolicy getScoringPolicy(String worldKey, String worldVersion);

    /** Seed of the scored variant (delegates to the adapter). */
    long getChallengeSeed(String worldKey, String worldVersion, long sessionSeed, int stage, int attemptNo);

    /** Public view of the world for clients. */
    WorldViewDto worldView(String worldKey, String worldVersion);

    /** Short description for lists. */
    WorldSummaryDto worldSummary(String worldKey, String worldVersion);
}
