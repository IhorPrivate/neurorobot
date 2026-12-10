package ua.nure.neurorobot.worlds.service;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.worlds.repository.WorldModuleStamp;
import ua.nure.neurorobot.worlds.robotics.RoboticsWorld;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/** Shared helpers of the service tests. */
final class WorldTestSupport {

    static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");

    private WorldTestSupport() {}

    static Clock clock() {
        return Clock.fixed(NOW, ZoneOffset.UTC);
    }

    /** What the repository reads from a {@code world_modules} row. */
    static WorldModuleStamp stamp(String sha, boolean active) {
        return new WorldModuleStamp() {
            @Override
            public String getContentSha256() {
                return sha;
            }

            @Override
            public boolean isActive() {
                return active;
            }
        };
    }

    /** The robotics world under another key, version and title (a valid manifest). */
    static WorldAdapter variant(String key, String version, String title) {
        ManifestBuilder builder = ManifestBuilder.from(new RoboticsWorld().manifest());
        builder.key = key;
        builder.version = version;
        builder.title = title;
        return new DelegatingWorld(new RoboticsWorld(), builder.build(), "");
    }

    /** A registry that serves one adapter and lists the given manifests; no database. */
    static final class FixedRegistry implements WorldRegistry {

        private final WorldAdapter adapter;
        private final List<WorldManifest> active;

        FixedRegistry(WorldAdapter adapter, List<WorldManifest> active) {
            this.adapter = adapter;
            this.active = active;
        }

        @Override
        public void register(WorldAdapter ignored) {
            throw new UnsupportedOperationException();
        }

        @Override
        public WorldAdapter get(String worldKey, String worldVersion) {
            WorldManifest m = adapter.manifest();
            if (!m.key().equals(worldKey) || !m.version().equals(worldVersion)) {
                throw new ApiException(ProblemCode.WORLD_NOT_FOUND, "not installed");
            }
            return adapter;
        }

        @Override
        public List<WorldManifest> listActive() {
            return active;
        }

        @Override
        public void validateManifest(WorldManifest manifest) {
            throw new UnsupportedOperationException();
        }
    }
}
