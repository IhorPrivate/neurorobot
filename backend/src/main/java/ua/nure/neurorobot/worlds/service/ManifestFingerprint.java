package ua.nure.neurorobot.worlds.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/**
 * Canonical JSON and content hash of a world version. Uses its own mapper, never the application bean, so that no
 * customiser of another feature can change a hash. The canonical form has the keys of every object sorted: the
 * manifest is first converted to nested maps and the maps are written by key, so neither the order of the record
 * components nor the order the record serialiser of a Jackson version emits changes the hash.
 */
final class ManifestFingerprint {

    private static final JsonMapper CANONICAL = JsonMapper.builder()
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
            .build();

    private ManifestFingerprint() {
    }

    /**
     * @param manifest manifest to serialise
     * @return JSON with the keys of every object sorted; the value stored in {@code world_modules.manifest}
     */
    static String canonicalJson(WorldManifest manifest) {
        // records become maps first: SORT_PROPERTIES_ALPHABETICALLY does not reorder record components (creator
        // properties), ORDER_MAP_ENTRIES_BY_KEYS sorts every map at every depth
        return CANONICAL.writeValueAsString(CANONICAL.convertValue(manifest, Map.class));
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
        return hex("SHA-256", content.toString());
    }

    /**
     * @param algorithm name of a {@link MessageDigest} algorithm
     * @param text      text hashed as UTF-8
     * @return lower-case hex digest
     * @throws IllegalStateException when the JVM has no provider of {@code algorithm}
     */
    static String hex(String algorithm, String text) {
        try {
            byte[] digest = MessageDigest.getInstance(algorithm).digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(algorithm + " is not available", e);
        }
    }
}
