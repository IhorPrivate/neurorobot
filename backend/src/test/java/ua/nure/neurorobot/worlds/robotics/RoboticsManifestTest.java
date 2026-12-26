package ua.nure.neurorobot.worlds.robotics;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/** The manifest of the adapter is the manifest of the contract. */
class RoboticsManifestTest {

    @Test
    @DisplayName("W20 T01 the adapter's manifest equals the JSON of contract section 17, read with a plain JsonMapper")
    void manifest_equalsContractJson() throws IOException {
        WorldManifest expected;
        try (InputStream json = getClass().getResourceAsStream("/worlds/robotics-1.1.0-manifest.json")) {
            assertThat(json).isNotNull();
            expected = JsonMapper.builder().build().readValue(json, WorldManifest.class);
        }

        assertThat(new RoboticsWorld().manifest()).isEqualTo(expected);
        // red when any number or text of RoboticsManifest differs from the contract (for example collisionPenalty 12 -> 10)
    }
}
