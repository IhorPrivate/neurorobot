package ua.nure.neurorobot.worlds.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/**
 * Canonical JSON and content hash of a world version. Uses its own mapper, never the application bean, so that no
 * customiser of another feature can change a hash.
 */
final class ManifestFingerprint {

    private static final JsonMapper CANONICAL = JsonMapper.builder()
            .enable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
            .build();

    private ManifestFingerprint() {
    }

    /**
     * @param manifest manifest to serialise
     * @return JSON with sorted properties and map keys; the value stored in {@code world_modules.manifest}
     */
    static String canonicalJson(WorldManifest manifest) {
        return CANONICAL.writeValueAsString(manifest);
    }

    /**
     * Hash of the manifest and of the scored variant of each level, so that a changed map changes the hash too.
     *
     * @param adapter world version
     * @return lower-case hex SHA-256
     */
    static String sha256(WorldAdapter adapter) {
        WorldManifest manifest = adapter.manifest();
        StringBuilder content = new StringBuilder(canonicalJson(manifest));
        for (LevelDefinition level : manifest.levels()) {
            content.append('\n').append(adapter.environmentDigest(level.challengeSeed(), level.stageNo()));
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(content.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
