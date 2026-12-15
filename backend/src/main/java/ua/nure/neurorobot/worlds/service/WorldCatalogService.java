package ua.nure.neurorobot.worlds.service;

import ua.nure.neurorobot.worlds.dto.WorldListResponse;

/**
 * The list of worlds a teacher can choose from (route {@code listWorlds}).
 * Called by the controllers of this module only. Owner: {@code feature/03-game-core-robotics}.
 */
public interface WorldCatalogService {

    /**
     * Installed active worlds, ordered by title.
     *
     * @return at most 50 worlds
     */
    WorldListResponse listWorlds();
}
