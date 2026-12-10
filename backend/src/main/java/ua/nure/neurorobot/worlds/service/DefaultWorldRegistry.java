package ua.nure.neurorobot.worlds.service;

import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentSkipListMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.worlds.repository.WorldModuleRepository;
import ua.nure.neurorobot.worlds.repository.WorldModuleStamp;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/**
 * Registry of the world adapters of this application. {@link #register} runs at start-up only (see
 * {@link WorldRegistryInitializer}) and is the only writer of {@code world_modules}.
 */
@Service
public class DefaultWorldRegistry implements WorldRegistry {

    private final WorldModuleRepository repository;
    private final Clock clock;
    private final Map<String, WorldAdapter> adapters = new ConcurrentSkipListMap<>();

    /**
     * @param repository access to {@code world_modules}
     * @param clock      application clock, for {@code created_at}
     */
    public DefaultWorldRegistry(WorldModuleRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /**
     * {@inheritDoc}
     *
     * @throws IllegalStateException when the version is registered twice, or its stored hash differs from the hash of
     *                               this adapter (the manifest changed under an unchanged version)
     */
    @Override
    @Transactional
    public void register(WorldAdapter adapter) {
        WorldManifest manifest = adapter.manifest();
        validateManifest(manifest);
        String id = id(manifest.key(), manifest.version());
        if (adapters.containsKey(id)) {
            throw new IllegalStateException("world " + manifest.key() + " " + manifest.version() + " is registered twice");
        }
        String sha = ManifestFingerprint.sha256(adapter);
        repository.insertIfAbsent(manifest.key(), manifest.version(), ManifestFingerprint.canonicalJson(manifest), sha,
                clock.instant());
        Optional<WorldModuleStamp> stamp = repository.findStamp(manifest.key(), manifest.version());
        if (stamp.isEmpty()) {
            throw new IllegalStateException("world " + manifest.key() + " " + manifest.version()
                    + ": the world_modules row cannot be read back after the insert");
        }
        String stored = stamp.get().getContentSha256();
        if (!sha.equals(stored)) {
            throw new IllegalStateException("world " + manifest.key() + " " + manifest.version()
                    + ": manifest changed under an unchanged version (stored content_sha256 " + stored + ", computed "
                    + sha + "); release the change as a new version");
        }
        adapters.put(id, adapter);
    }

    @Override
    public WorldAdapter get(String worldKey, String worldVersion) {
        WorldAdapter adapter = adapters.get(id(worldKey, worldVersion));
        if (adapter == null) {
            throw new ApiException(ProblemCode.WORLD_NOT_FOUND, "World " + worldKey + " " + worldVersion + " is not installed.");
        }
        return adapter;
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorldManifest> listActive() {
        return adapters.values().stream()
                .map(WorldAdapter::manifest)
                .filter(m -> repository.findStamp(m.key(), m.version()).map(WorldModuleStamp::isActive).orElse(false))
                .sorted(Comparator.comparing(WorldManifest::title).thenComparing(WorldManifest::key)
                        .thenComparing(WorldManifest::version))
                .toList();
    }

    @Override
    public void validateManifest(WorldManifest manifest) {
        List<String> violations = ManifestValidator.violations(manifest);
        if (!violations.isEmpty()) {
            throw new IllegalArgumentException(String.join("; ", violations));
        }
    }

    private static String id(String key, String version) {
        return key + "@" + version;
    }
}
