package ua.nure.neurorobot.worlds.service;

import java.util.List;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/** Registry of trusted world versions. Adapters are Spring beans; rows of world_modules are written at startup. */
public interface WorldRegistry {

    /** Validates the manifest and stores it in world_modules when the version is new. */
    void register(WorldAdapter adapter);

    /** @throws ua.nure.neurorobot.infra.error.ApiException WORLD_NOT_FOUND */
    WorldAdapter get(String worldKey, String worldVersion);

    /** Manifests of active worlds, ordered by title. */
    List<WorldManifest> listActive();

    /** @throws IllegalArgumentException with every violation found (ranges, duplicate keys, unknown references) */
    void validateManifest(WorldManifest manifest);
}
