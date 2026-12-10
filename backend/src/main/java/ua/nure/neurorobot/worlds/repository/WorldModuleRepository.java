package ua.nure.neurorobot.worlds.repository;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ua.nure.neurorobot.worlds.model.WorldModule;
import ua.nure.neurorobot.worlds.model.WorldModuleId;

/**
 * Database access to {@link WorldModule} (table {@code world_modules}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/03-game-core-robotics}.
 * Rows are read through {@link #findStamp} only: other rows may hold a manifest that is not a world manifest.
 */
public interface WorldModuleRepository extends JpaRepository<WorldModule, WorldModuleId> {

    /**
     * Inserts a row unless the version is already installed.
     *
     * @param key      world key
     * @param version  world version
     * @param manifest canonical manifest JSON
     * @param sha      content hash, lower-case hex
     * @param createdAt time of installation, from the application clock
     * @return 1 when the row was written, 0 when the version existed
     */
    @Modifying
    @Query(nativeQuery = true, value = "INSERT INTO world_modules (world_key, world_version, manifest, content_sha256, created_at) "
            + "VALUES (:key, :version, CAST(:manifest AS jsonb), :sha, :createdAt) "
            + "ON CONFLICT (world_key, world_version) DO NOTHING")
    int insertIfAbsent(@Param("key") String key, @Param("version") String version, @Param("manifest") String manifest,
            @Param("sha") String sha, @Param("createdAt") Instant createdAt);

    /**
     * Reads the hash and the active flag of one installed version.
     *
     * @param key     world key
     * @param version world version
     * @return the stamp, empty when the version is not installed
     */
    @Query("select m.contentSha256 as contentSha256, m.active as active from WorldModule m "
            + "where m.id.worldKey = :key and m.id.worldVersion = :version")
    Optional<WorldModuleStamp> findStamp(@Param("key") String key, @Param("version") String version);
}
