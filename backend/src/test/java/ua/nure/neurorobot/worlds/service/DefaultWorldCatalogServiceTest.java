package ua.nure.neurorobot.worlds.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.worlds.dto.WorldListResponse;
import ua.nure.neurorobot.worlds.dto.WorldSummaryDto;
import ua.nure.neurorobot.worlds.robotics.RoboticsWorld;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/** The summary and the list a teacher chooses a world from. */
class DefaultWorldCatalogServiceTest {

    private final RoboticsWorld world = new RoboticsWorld();

    @Test
    @DisplayName("T56 worldSummary has the levels [1 Architect, 2 Trainer]; listWorlds keeps the order of listActive and lists at most 50")
    void summaryAndList() {
        WorldSummaryDto summary =
                new DefaultWorldConfigService(new WorldTestSupport.FixedRegistry(world, List.of(world.manifest())))
                        .worldSummary("robotics", "1.0.0");

        assertThat(summary.worldKey()).isEqualTo("robotics");
        assertThat(summary.title()).isEqualTo("Robotics");
        assertThat(summary.levels()).hasSize(2);
        assertThat(summary.levels().get(0).stageNo()).isEqualTo(1);
        assertThat(summary.levels().get(0).name()).isEqualTo("Architect");
        assertThat(summary.levels().get(1).stageNo()).isEqualTo(2);
        assertThat(summary.levels().get(1).name()).isEqualTo("Trainer");

        // the catalog keeps the order the registry gives (the registry sorts), it does not sort again
        WorldManifest zeta = ManifestBuilder.from(world.manifest()).build();
        ManifestBuilder alpha = ManifestBuilder.from(world.manifest());
        alpha.key = "alpha-world";
        alpha.title = "Alpha";
        List<WorldManifest> ordered = List.of(zeta, alpha.build());
        WorldListResponse list = new DefaultWorldCatalogService(new WorldTestSupport.FixedRegistry(world, ordered)).listWorlds();
        assertThat(list.items().stream().map(WorldSummaryDto::worldKey).toList()).containsExactly("robotics", "alpha-world");

        List<WorldManifest> many = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            many.add(world.manifest());
        }
        assertThat(new DefaultWorldCatalogService(new WorldTestSupport.FixedRegistry(world, many)).listWorlds().items())
                .hasSize(50);
        // red when the summary levels are reversed or the list is re-sorted
    }
}
