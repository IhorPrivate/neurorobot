package ua.nure.neurorobot.worlds.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import ua.nure.neurorobot.support.AbstractIT;
import ua.nure.neurorobot.support.SessionFixture;
import ua.nure.neurorobot.worlds.repository.WorldModuleRepository;
import ua.nure.neurorobot.worlds.robotics.RoboticsWorld;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/**
 * The world registry on real PostgreSQL. The registry bean has installed the robotics world at start-up; a restart
 * is simulated with a second registry object over the same repository, inside a transaction as the real one runs.
 */
class WorldRegistryIT extends AbstractIT {

    private static final String TEST_WORLD = "test-world";

    @Autowired
    private WorldRegistry registry;

    @Autowired
    private WorldModuleRepository repository;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private Clock clock;

    @AfterEach
    void deleteTestWorld() {
        jdbc.update("DELETE FROM world_modules WHERE world_key = ?", TEST_WORLD);
    }

    private void registerInFreshRegistry(WorldAdapter adapter) {
        DefaultWorldRegistry fresh = new DefaultWorldRegistry(repository, clock);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> fresh.register(adapter));
    }

    private long rowsOf(String key, String version) {
        return jdbc.queryForObject("SELECT count(*) FROM world_modules WHERE world_key = ? AND world_version = ?",
                Long.class, key, version);
    }

    @Test
    @DisplayName("I01 T58 after start-up world_modules holds robotics 1.1.0 only, with the fingerprint, five levels and active; a second register keeps one row")
    void startUp_installedRobotics() {
        Map<String, Object> row = jdbc.queryForMap("SELECT content_sha256, manifest->>'key' AS key, "
                + "jsonb_array_length(manifest->'levels') AS levels, manifest->'levels'->4->>'challengeSeed' AS seed, "
                + "active FROM world_modules WHERE world_key = 'robotics' AND world_version = '1.1.0'");

        assertThat(row.get("content_sha256")).isEqualTo(ManifestFingerprint.sha256(new RoboticsWorld()));
        assertThat(row.get("key")).isEqualTo("robotics");
        assertThat(row.get("levels")).isEqualTo(5);
        assertThat(row.get("seed")).isEqualTo("5005");
        assertThat(row.get("active")).isEqualTo(true);

        registerInFreshRegistry(new RoboticsWorld());

        assertThat(rowsOf("robotics", "1.1.0")).isEqualTo(1L);
        assertThat(rowsOf("robotics", "1.0.0")).isEqualTo(0L);
        // red when the version is left at 1.0.0, the initializer is not called or a second register writes a second row
    }

    @Test
    @DisplayName("T59 a test world registers; a changed copy under the same version is refused and the stored hash stays")
    void changedManifest_isRefusedByTheDatabaseRow() {
        WorldAdapter original = WorldTestSupport.variant(TEST_WORLD, "1.0.0", "Test world");
        registerInFreshRegistry(original);
        String storedHash = jdbc.queryForObject(
                "SELECT content_sha256 FROM world_modules WHERE world_key = ? AND world_version = '1.0.0'", String.class,
                TEST_WORLD);
        assertThat(storedHash).isEqualTo(ManifestFingerprint.sha256(original));

        WorldAdapter changed = WorldTestSupport.variant(TEST_WORLD, "1.0.0", "Test world, changed");
        assertThatThrownBy(() -> registerInFreshRegistry(changed))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(TEST_WORLD)
                .hasMessageContaining("1.0.0");

        assertThat(jdbc.queryForObject(
                "SELECT content_sha256 FROM world_modules WHERE world_key = ? AND world_version = '1.0.0'", String.class,
                TEST_WORLD)).isEqualTo(storedHash);
        assertThat(rowsOf(TEST_WORLD, "1.0.0")).isEqualTo(1L);
        // red when the insert is ON CONFLICT DO UPDATE (the changed hash would overwrite the stored one)
    }

    @Test
    @DisplayName("I02 T60 a foreign world_modules row with manifest {} is never read: listActive holds only robotics 1.1.0 and register still works")
    void foreignRows_areNeverRead() {
        SessionFixture fixture = SessionFixture.create(jdbc, Instant.now().plus(4, ChronoUnit.HOURS));
        try {
            List<WorldManifest> active = registry.listActive();

            assertThat(active.stream().map(m -> m.key() + "@" + m.version()).toList()).containsExactly("robotics@1.1.0");
            registerInFreshRegistry(new RoboticsWorld());
            assertThat(rowsOf(fixture.worldKey(), "1.0.0")).isEqualTo(1L);
        } finally {
            fixture.delete(jdbc);
        }
        // red when listActive is built from repository.findAll() (the row with manifest {} breaks or is listed)
    }
}
