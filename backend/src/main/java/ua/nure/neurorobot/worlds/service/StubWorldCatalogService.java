package ua.nure.neurorobot.worlds.service;

import org.springframework.stereotype.Service;
import ua.nure.neurorobot.worlds.dto.WorldListResponse;

/**
 * Skeleton stand-in for {@link WorldCatalogService} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/03-game-core-robotics} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubWorldCatalogService implements WorldCatalogService {

    @Override
    public WorldListResponse listWorlds() {
        throw new UnsupportedOperationException("WorldCatalogService.listWorlds is not implemented yet (feature/03-game-core-robotics)");
    }
}
