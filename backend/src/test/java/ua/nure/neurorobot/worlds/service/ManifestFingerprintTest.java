package ua.nure.neurorobot.worlds.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.Provider;
import java.security.Security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.worlds.robotics.RoboticsWorld;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/** The content hash of a world version covers the manifest and the maps. */
class ManifestFingerprintTest {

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
    }

    @Test
    @DisplayName("T65 a JVM without a SHA-256 provider makes environmentDigest and sha256 fail with IllegalStateException")
    void sha256_withoutSha256Provider_throwsIllegalState() {
        WorldAdapter world = new RoboticsWorld();
        WorldAdapter fixedDigestWorld = new DelegatingWorld(world, world.manifest(), "", "fixed-digest");
        Provider sun = Security.getProvider("SUN");

        // SUN is the only provider of SHA-256 in the JDK; it is put back at its place whatever happens
        Security.removeProvider("SUN");
        try {
            // the world cannot compute its own digest, and the fingerprint cannot hash the text
            assertThatThrownBy(() -> world.environmentDigest(1001L, 1)).isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> ManifestFingerprint.sha256(fixedDigestWorld)).isInstanceOf(IllegalStateException.class);
        } finally {
            Security.insertProviderAt(sun, 1);
        }

        assertThat(ManifestFingerprint.sha256(world)).matches("[0-9a-f]{64}");
        // red when the NoSuchAlgorithmException is not translated (a checked exception would escape)
    }
}
