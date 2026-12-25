package ua.nure.neurorobot.worlds.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.worlds.robotics.RoboticsWorld;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/** The content hash of a world version covers the manifest and the maps. */
class ManifestFingerprintTest {

    /** Reads and writes with the default settings, as the application mapper does. */
    private static final JsonMapper READER = JsonMapper.builder().build();

    /**
     * The stored {@code content_sha256} of robotics 1.1.0: the SHA-256 of the sorted-key canonical JSON of its manifest
     * followed by the environment digests of its levels.
     */
    private static final String ROBOTICS_1_1_0_FINGERPRINT = "ef6adcac0c0295aac5aecacab25e31a5d656b17600bb4152ab7299f34023f514";

    @Test
    @DisplayName("V08 T47 / BT-5 sha256 is equal for equal content, differs for a changed title or a changed environment digest, 64 lower-case hex")
    void sha256_coversManifestAndDigests() {
        WorldAdapter world = new RoboticsWorld();
        WorldManifest manifest = world.manifest();
        ManifestBuilder retitled = ManifestBuilder.from(manifest);
        retitled.title = "Robotics (renamed)";

        String hash = ManifestFingerprint.sha256(world);

        assertThat(hash).matches("[0-9a-f]{64}");
        assertThat(ManifestFingerprint.sha256(new RoboticsWorld())).isEqualTo(hash);
        assertThat(ManifestFingerprint.sha256(new DelegatingWorld(world, retitled.build(), ""))).isNotEqualTo(hash);
        assertThat(ManifestFingerprint.sha256(new DelegatingWorld(world, manifest, ""))).isEqualTo(hash);
        assertThat(ManifestFingerprint.sha256(new DelegatingWorld(world, manifest, "-other-map"))).isNotEqualTo(hash);
        // red when the environment digests are left out of the hashed text (the last comparison would be equal)

        assertThat(hash).as("fingerprint of robotics 1.1.0: a change stops every existing environment at start-up")
                .isEqualTo(ROBOTICS_1_1_0_FINGERPRINT);
        // red when one byte of the canonical JSON or of a map changes, or when canonicalJson stops sorting the keys (the old
        // order-dependent form gave fda0da05...f637)
    }

    @Test
    @DisplayName("BT-6 canonicalJson writes the keys of every object in ascending order and loses no content")
    void canonicalJson_sortsKeysAtEveryDepth_withoutChangingContent() {
        WorldManifest manifest = new RoboticsWorld().manifest();

        String canonical = ManifestFingerprint.canonicalJson(manifest);

        JsonNode tree = READER.readTree(canonical);
        assertThat(tree.isObject()).isTrue();
        assertKeysAscending(tree, "$");
        // same content as the default serialisation of the manifest, whatever the key order there
        assertThat(tree).isEqualTo(READER.readTree(READER.writeValueAsString(manifest)));
        // red when canonicalJson goes back to writeValueAsString(manifest): the top-level keys are in component order
    }

    private static void assertKeysAscending(JsonNode node, String path) {
        if (node.isObject()) {
            List<String> keys = new ArrayList<>();
            for (Map.Entry<String, JsonNode> entry : node.properties()) {
                keys.add(entry.getKey());
                assertKeysAscending(entry.getValue(), path + "." + entry.getKey());
            }
            assertThat(keys).as("keys of " + path).isSorted();
        } else if (node.isArray()) {
            int index = 0;
            for (JsonNode element : node) {
                assertKeysAscending(element, path + "[" + index++ + "]");
            }
        }
    }

    @Test
    @DisplayName("T65 hex with an algorithm the JVM has no provider of fails with IllegalStateException; with SHA-256 it is the standard digest")
    void hex_withUnknownAlgorithm_throwsIllegalState() {
        assertThatThrownBy(() -> ManifestFingerprint.hex("NO-SUCH-ALGORITHM", "x"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("NO-SUCH-ALGORITHM");
        assertThat(ManifestFingerprint.hex("SHA-256", "abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        // red when the NoSuchAlgorithmException is not translated (a checked exception would escape)
    }
}
