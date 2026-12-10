package ua.nure.neurorobot.worlds.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.worlds.repository.WorldModuleRepository;
import ua.nure.neurorobot.worlds.robotics.RoboticsWorld;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/** The start-up path: every adapter bean is installed, a refusal stops the application. */
class WorldRegistryInitializerTest {

    /** Remembers what it is asked to register, in order. */
    private static final class RecordingRegistry implements WorldRegistry {

        final List<String> registered = new ArrayList<>();

        @Override
        public void register(WorldAdapter adapter) {
            registered.add(adapter.manifest().key() + "@" + adapter.manifest().version());
        }

        @Override
        public WorldAdapter get(String worldKey, String worldVersion) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<WorldManifest> listActive() {
            return List.of();
        }

        @Override
        public void validateManifest(WorldManifest manifest) {
            throw new UnsupportedOperationException();
        }
    }

    private static DefaultWorldRegistry realRegistryOver(WorldAdapter... adapters) {
        WorldModuleRepository repository = mock(WorldModuleRepository.class);
        for (WorldAdapter adapter : adapters) {
            when(repository.findStamp(adapter.manifest().key(), adapter.manifest().version()))
                    .thenReturn(Optional.of(WorldTestSupport.stamp(ManifestFingerprint.sha256(adapter), true)));
        }
        return new DefaultWorldRegistry(repository, WorldTestSupport.clock());
    }

    @Test
    @DisplayName("T52 the initializer registers every adapter bean; equal key and version fail start-up; an invalid manifest fails with the validator's message")
    void afterSingletonsInstantiated_registersAdaptersAndFailsOnRefusal() {
        RecordingRegistry recording = new RecordingRegistry();
        WorldAdapter second = WorldTestSupport.variant("alpha-world", "1.0.0", "Alpha");
        new WorldRegistryInitializer(List.of(new RoboticsWorld(), second), recording).afterSingletonsInstantiated();
        assertThat(recording.registered).containsExactly("alpha-world@1.0.0", "robotics@1.0.0");

        WorldAdapter twin = new RoboticsWorld();
        WorldAdapter twin2 = new RoboticsWorld();
        DefaultWorldRegistry realRegistry = realRegistryOver(twin);
        assertThatThrownBy(() -> new WorldRegistryInitializer(List.of(twin, twin2), realRegistry).afterSingletonsInstantiated())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("robotics")
                .hasMessageContaining("1.0.0");

        WorldAdapter invalid = WorldTestSupport.variant("Bad Key", "1.0.0", "Invalid");
        assertThatThrownBy(() -> new WorldRegistryInitializer(List.of(invalid), realRegistryOver()).afterSingletonsInstantiated())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("key must match");
        // red when the duplicate check of the registry is removed (the second robotics would be accepted)
    }
}
