package ua.nure.neurorobot.worlds.service;

import java.util.List;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/**
 * Skeleton stand-in for {@link WorldRegistry} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/03-game-core-robotics} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubWorldRegistry implements WorldRegistry {

    @Override
    public void register(WorldAdapter adapter) {
        throw new UnsupportedOperationException("WorldRegistry.register is not implemented yet (feature/03-game-core-robotics)");
    }

    @Override
    public WorldAdapter get(String worldKey, String worldVersion) {
        throw new UnsupportedOperationException("WorldRegistry.get is not implemented yet (feature/03-game-core-robotics)");
    }

    @Override
    public List<WorldManifest> listActive() {
        return List.of();
    }

    @Override
    public void validateManifest(WorldManifest manifest) {
        throw new UnsupportedOperationException("WorldRegistry.validateManifest is not implemented yet (feature/03-game-core-robotics)");
    }
}
