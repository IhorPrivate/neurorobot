package ua.nure.neurorobot.worlds.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.worlds.repository.WorldModuleRepository;
import ua.nure.neurorobot.worlds.robotics.RoboticsWorld;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;

/** Installation and lookup of world versions, with a mocked {@code world_modules} repository. */
class DefaultWorldRegistryTest {

    private WorldModuleRepository repository;
    private DefaultWorldRegistry registry;

    @BeforeEach
    void setUp() {
        repository = mock(WorldModuleRepository.class);
        registry = new DefaultWorldRegistry(repository, WorldTestSupport.clock());
    }

    /** The repository holds a row of this adapter with the given hash and active flag. */
    private void rowExists(WorldAdapter adapter, String sha, boolean active) {
        when(repository.findStamp(adapter.manifest().key(), adapter.manifest().version()))
                .thenReturn(Optional.of(WorldTestSupport.stamp(sha, active)));
    }

    private static ApiException apiFailure(Runnable call) {
        try {
            call.run();
        } catch (ApiException e) {
            return e;
        }
        throw new AssertionError("expected an ApiException");
    }

    @Test
    @DisplayName("V09 T48 register of a new version inserts the canonical JSON with the hash and the clock time, then serves the adapter")
    void register_newVersion_insertsAndServes() {
        RoboticsWorld world = new RoboticsWorld();
        String sha = ManifestFingerprint.sha256(world);
        when(repository.insertIfAbsent("robotics", "1.1.0", ManifestFingerprint.canonicalJson(world.manifest()), sha,
                WorldTestSupport.NOW)).thenReturn(1);
        rowExists(world, sha, true);

        registry.register(world);

        verify(repository).insertIfAbsent("robotics", "1.1.0", ManifestFingerprint.canonicalJson(world.manifest()), sha,
                WorldTestSupport.NOW);
        verify(repository).findStamp("robotics", "1.1.0");
        assertThat(registry.get("robotics", "1.1.0")).isSameAs(world);
        assertThat(registry.listActive()).containsExactly(world.manifest());

        // a version whose stored hash differs is not served after the refusal
        WorldAdapter other = WorldTestSupport.variant("other-world", "1.0.0", "Other");
        rowExists(other, "b".repeat(64), true);
        assertThatThrownBy(() -> registry.register(other)).isInstanceOf(IllegalStateException.class);
        assertThat(apiFailure(() -> registry.get("other-world", "1.0.0")).code()).isEqualTo(ProblemCode.WORLD_NOT_FOUND);
        // red when the adapter is stored before the hash check (a refused version would still be served)
    }

    @Test
    @DisplayName("T49 a row with the same hash is accepted: no exception, the adapter is served (restart)")
    void register_rowWithSameHash_isAccepted() {
        RoboticsWorld world = new RoboticsWorld();
        rowExists(world, ManifestFingerprint.sha256(world), true);

        registry.register(world);

        assertThat(registry.get("robotics", "1.1.0")).isSameAs(world);
        // red when an existing row is treated as an error
    }

    @Test
    @DisplayName("T50 a row with another hash is refused with IllegalStateException naming key and version; get then throws WORLD_NOT_FOUND")
    void register_rowWithOtherHash_isRefused() {
        RoboticsWorld world = new RoboticsWorld();
        rowExists(world, "a".repeat(64), true);

        assertThatThrownBy(() -> registry.register(world))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("robotics")
                .hasMessageContaining("1.1.0")
                .hasMessageContaining("stored content_sha256 " + "a".repeat(64))
                .hasMessageContaining("computed " + ManifestFingerprint.sha256(world))
                .hasMessageContaining("release the change as a new version");
        assertThat(apiFailure(() -> registry.get("robotics", "1.1.0")).code()).isEqualTo(ProblemCode.WORLD_NOT_FOUND);

        // a row that cannot be read back after the insert is refused as well
        WorldAdapter lost = WorldTestSupport.variant("lost-world", "1.0.0", "Lost");
        assertThatThrownBy(() -> registry.register(lost)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("lost-world 1.0.0: the world_modules row cannot be read back after the insert");
        assertThat(apiFailure(() -> registry.get("lost-world", "1.0.0")).code()).isEqualTo(ProblemCode.WORLD_NOT_FOUND);
        // red when the hash comparison is removed (the changed manifest would be served),
        // or when the message loses either hash or the remedy (R1-O1)
    }

    @Test
    @DisplayName("T51 unknown world is WORLD_NOT_FOUND; an inactive row is served but not listed; the list is ordered by title, key, version")
    void lookups_getAndListActive() {
        assertThat(apiFailure(() -> registry.get("x", "1.0.0")).code()).isEqualTo(ProblemCode.WORLD_NOT_FOUND);

        WorldAdapter robotics = new RoboticsWorld();
        WorldAdapter robotics12 = WorldTestSupport.variant("robotics", "1.2.0", "Robotics");
        WorldAdapter sameTitle = WorldTestSupport.variant("abc-world", "1.0.0", "Robotics");
        WorldAdapter first = WorldTestSupport.variant("zzz", "1.0.0", "Alpha");
        WorldAdapter inactive = WorldTestSupport.variant("off-world", "1.0.0", "Aardvark");
        WorldAdapter vanished = WorldTestSupport.variant("gone-world", "1.0.0", "Aaa");
        for (WorldAdapter adapter : List.of(robotics, robotics12, sameTitle, first)) {
            rowExists(adapter, ManifestFingerprint.sha256(adapter), true);
        }
        rowExists(inactive, ManifestFingerprint.sha256(inactive), false);
        rowExists(vanished, ManifestFingerprint.sha256(vanished), true);
        for (WorldAdapter adapter : List.of(robotics12, sameTitle, first, inactive, robotics, vanished)) {
            registry.register(adapter);
        }
        // the row of one world disappears after the start-up
        when(repository.findStamp("gone-world", "1.0.0")).thenReturn(Optional.empty());

        assertThat(registry.get("off-world", "1.0.0")).isSameAs(inactive);
        List<String> listed = registry.listActive().stream().map(m -> m.key() + "@" + m.version()).toList();
        assertThat(listed).containsExactly("zzz@1.0.0", "abc-world@1.0.0", "robotics@1.1.0", "robotics@1.2.0");
        // red when listActive ignores the active flag (off-world would be listed)
    }
}
