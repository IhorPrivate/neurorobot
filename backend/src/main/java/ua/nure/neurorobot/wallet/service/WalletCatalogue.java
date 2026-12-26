package ua.nure.neurorobot.wallet.service;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionWorld;
import ua.nure.neurorobot.worlds.sdk.EconomyPolicy;
import ua.nure.neurorobot.worlds.sdk.UpgradeDefinition;
import ua.nure.neurorobot.worlds.service.WorldConfigService;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

/** Reads the economy and the shop catalogue of a world; prices and keys come only from its manifest. */
@Component
class WalletCatalogue {

    private static final int FIRST_SHOP_STAGE = 1;

    private final WorldRegistry worldRegistry;
    private final WorldConfigService worldConfig;
    private final SessionQuery sessionQuery;

    WalletCatalogue(WorldRegistry worldRegistry, WorldConfigService worldConfig, SessionQuery sessionQuery) {
        this.worldRegistry = worldRegistry;
        this.worldConfig = worldConfig;
        this.sessionQuery = sessionQuery;
    }

    /**
     * Economy policy of a world.
     *
     * @param worldKey     world key
     * @param worldVersion world version
     * @return the policy of its manifest
     */
    EconomyPolicy economy(String worldKey, String worldVersion) {
        return worldRegistry.get(worldKey, worldVersion).manifest().economy();
    }

    /**
     * Every shop item of a world in manifest order.
     *
     * @param worldKey     world key
     * @param worldVersion world version
     * @return the upgrades of its manifest
     */
    List<UpgradeDefinition> catalogue(String worldKey, String worldVersion) {
        return worldRegistry.get(worldKey, worldVersion).manifest().upgrades();
    }

    /**
     * The item with this key when it is sold at the stage.
     *
     * @param worldKey     world key
     * @param worldVersion world version
     * @param stage        stage number; outside the levels of the world nothing is sold
     * @param key          item key
     * @return the item, or empty
     */
    Optional<UpgradeDefinition> soldAt(String worldKey, String worldVersion, int stage, String key) {
        return allowedAt(worldKey, worldVersion, stage).stream().filter(item -> item.key().equals(key)).findFirst();
    }

    /**
     * Keys of the items sold at the stage.
     *
     * @param worldKey     world key
     * @param worldVersion world version
     * @param stage        stage number; outside the levels of the world nothing is sold
     * @return the keys, empty outside the levels of the world
     */
    Set<String> soldKeysAt(String worldKey, String worldVersion, int stage) {
        return allowedAt(worldKey, worldVersion, stage).stream().map(UpgradeDefinition::key).collect(Collectors.toSet());
    }

    /**
     * World of a session.
     *
     * @param sessionId the session
     * @return its world key, version and seed
     */
    SessionWorld worldOfSession(UUID sessionId) {
        return sessionQuery.world(sessionId);
    }

    private List<UpgradeDefinition> allowedAt(String worldKey, String worldVersion, int stage) {
        if (stage < FIRST_SHOP_STAGE || stage > worldConfig.worldSummary(worldKey, worldVersion).levels().size()) {
            return List.of();
        }
        return worldConfig.getAllowedUpgrades(worldKey, worldVersion, stage);
    }
}
