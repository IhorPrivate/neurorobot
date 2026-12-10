package ua.nure.neurorobot.worlds.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ua.nure.neurorobot.worlds.model.WorldModule;
import ua.nure.neurorobot.worlds.model.WorldModuleId;

/**
 * Database access to {@link WorldModule} (table {@code world_modules}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/03-game-core-robotics}.
 */
public interface WorldModuleRepository extends JpaRepository<WorldModule, WorldModuleId> {
}
