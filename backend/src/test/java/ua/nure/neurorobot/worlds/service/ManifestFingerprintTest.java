package ua.nure.neurorobot.worlds.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.worlds.robotics.RoboticsWorld;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/** The content hash of a world version covers the manifest and the maps. */
class ManifestFingerprintTest {

    /**
     * The stored {@code content_sha256} of robotics 1.0.0, taken from the line {@code ROBOTICS_1_0_0_FINGERPRINT=} that
     * this test printed in the CI log (commit 59ed21a; the canonical JSON of Jackson 3 differs from Jackson 2's).
     */
    private static final String ROBOTICS_1_0_0_FINGERPRINT = "fda0da055fbe7f198404d7a5459129a407bc9575f1e75141d274df877151f637";

    @Test
    @DisplayName("T47 sha256 is equal for equal content, differs for a changed title or a changed environment digest, 64 lower-case hex")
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

        // R1-O2: printed once so that CI shows the value the pinned constant must equal
        System.out.println("ROBOTICS_1_0_0_FINGERPRINT=" + hash);
        assertThat(hash).as("fingerprint of robotics 1.0.0: a change stops every existing environment at start-up")
                .isEqualTo(ROBOTICS_1_0_0_FINGERPRINT);
        // red when one byte of the canonical JSON or of a map changes (Jackson or JDK upgrade, manifest edit)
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
