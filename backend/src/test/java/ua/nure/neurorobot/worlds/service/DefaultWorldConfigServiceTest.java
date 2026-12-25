package ua.nure.neurorobot.worlds.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.worlds.dto.WorldViewDto;
import ua.nure.neurorobot.worlds.robotics.RoboticsWorld;
import ua.nure.neurorobot.worlds.sdk.CtaConfig;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.ScoringPolicy;
import ua.nure.neurorobot.worlds.sdk.UpgradeDefinition;

/** Rule reads of the config service over the robotics world, with a fixed in-memory registry. */
class DefaultWorldConfigServiceTest {

    private final RoboticsWorld world = new RoboticsWorld();
    private final DefaultWorldConfigService service =
            new DefaultWorldConfigService(new WorldTestSupport.FixedRegistry(world, List.of(world.manifest())));

    @Test
    @DisplayName("V04 T53 stage definitions of 1 to 5, stages 0 and 6 throw, scoring policy 12/6/3/0.5/0.5, challenge seed 2002 for stage 2 and 5005 for stage 5")
    void ruleReads() {
        LevelDefinition one = service.getStageDefinition("robotics", "1.1.0", 1);
        LevelDefinition two = service.getStageDefinition("robotics", "1.1.0", 2);

        assertThat(one.stageNo()).isEqualTo(1);
        assertThat(one.name()).isEqualTo("Architect");
        assertThat(one.tickLimit()).isEqualTo(30);
        assertThat(two.stageNo()).isEqualTo(2);
        assertThat(two.name()).isEqualTo("Trainer");
        assertThat(two.tickLimit()).isEqualTo(50);
        LevelDefinition three = service.getStageDefinition("robotics", "1.1.0", 3);
        LevelDefinition four = service.getStageDefinition("robotics", "1.1.0", 4);
        LevelDefinition five = service.getStageDefinition("robotics", "1.1.0", 5);
        assertThat(three.name()).isEqualTo("Navigator");
        assertThat(three.tickLimit()).isEqualTo(60);
        assertThat(four.name()).isEqualTo("Pathfinder");
        assertThat(four.tickLimit()).isEqualTo(70);
        assertThat(five.name()).isEqualTo("Traveller");
        assertThat(five.tickLimit()).isEqualTo(60);
        assertThatThrownBy(() -> service.getStageDefinition("robotics", "1.1.0", 6)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.getStageDefinition("robotics", "1.1.0", 0)).isInstanceOf(IllegalArgumentException.class);
        assertThat(service.getScoringPolicy("robotics", "1.1.0")).isEqualTo(new ScoringPolicy(12, 6, 3, 0.5, 0.5));
        assertThat(service.getChallengeSeed("robotics", "1.1.0", 7L, 2, 1)).isEqualTo(2002L);
        assertThat(service.getChallengeSeed("robotics", "1.1.0", 7L, 1, 3)).isEqualTo(1001L);
        assertThat(service.getChallengeSeed("robotics", "1.1.0", 7L, 5, 1)).isEqualTo(5005L);
        // red when the stage index is off by one (stage 1 would return the Trainer level)
    }

    @Test
    @DisplayName("V05 T54 allowed upgrades: stage 1 is [train.demo], stage 2 the 5 keys, stages 3 to 5 add train.starter first")
    void allowedUpgrades_perStage() {
        List<String> stage1 = service.getAllowedUpgrades("robotics", "1.1.0", 1).stream().map(UpgradeDefinition::key).toList();
        List<String> stage2 = service.getAllowedUpgrades("robotics", "1.1.0", 2).stream().map(UpgradeDefinition::key).toList();

        assertThat(stage1).containsExactly("train.demo");
        assertThat(stage2).containsExactly("train.small", "train.medium", "train.large", "sensor.hazard_ahead", "sensor.bonus_side");
        for (int stage = 3; stage <= 5; stage++) {
            assertThat(service.getAllowedUpgrades("robotics", "1.1.0", stage).stream().map(UpgradeDefinition::key).toList())
                    .as("stage %d", stage)
                    .containsExactly("train.starter", "train.small", "train.medium", "train.large", "sensor.hazard_ahead",
                            "sensor.bonus_side");
        }

        // an item that a level lists but that is not sold at that stage is not offered (the registry's validator forbids
        // such a manifest, the service must still not trust it)
        ManifestBuilder builder = ManifestBuilder.from(world.manifest());
        LevelDefinition level = world.manifest().levels().get(0);
        builder.firstLevel(new LevelDefinition(level.stageNo(), level.name(), level.maxAttempts(), level.tickLimit(),
                level.tickIntervalMs(), level.baseObservationKeys(), level.allowedArchitectures(), level.defaultArchitecture(),
                level.editableWeightSelectors(), List.of("train.demo", "train.small"), level.allowedStrategies(),
                level.challengeSeed()));
        DelegatingWorld inconsistent = new DelegatingWorld(world, builder.build(), "");
        DefaultWorldConfigService lenient =
                new DefaultWorldConfigService(new WorldTestSupport.FixedRegistry(inconsistent, List.of(inconsistent.manifest())));
        assertThat(lenient.getAllowedUpgrades("robotics", "1.1.0", 1).stream().map(UpgradeDefinition::key).toList())
                .containsExactly("train.demo");
        // red when the stages of the upgrades are ignored (stage 1 would list the stage-2 items it names)
    }

    @Test
    @DisplayName("V06 T55 worldView shows 6 observations, 3 actions, the levels, 3 strategies, step 0.05, no cta, and hides seed, reward and learning rate")
    void worldView_isThePublicView() {
        WorldViewDto view = service.worldView("robotics", "1.1.0");

        assertThat(view.worldKey()).isEqualTo("robotics");
        assertThat(view.worldVersion()).isEqualTo("1.1.0");
        assertThat(view.observations()).hasSize(6);
        assertThat(view.actions()).hasSize(3);
        assertThat(view.levels()).hasSize(5);
        assertThat(view.levels().stream().map(l -> l.weightsEditable()).toList())
                .containsExactly(false, true, true, true, true);
        assertThat(view.levels().stream().map(l -> l.theoreticalMinTicks()).toList()).containsExactly(9, 13, 16, 17, 16);
        assertThat(view.levels().stream().map(l -> l.scene().get("width")).toList()).containsExactly(6, 8, 10, 11, 10);
        assertThat(view.levels().get(3).scene().get("goalSensorRange")).isEqualTo(4);
        assertThat((List<?>) view.levels().get(4).scene().get("practiceScenes")).hasSize(2);
        for (int i = 0; i < 3; i++) {
            assertThat(view.levels().get(i).scene()).as("level %d", i + 1)
                    .doesNotContainKey("goalSensorRange")
                    .doesNotContainKey("practiceScenes");
        }
        assertThat(view.strategies()).hasSize(3);
        assertThat(view.strategies().stream().map(s -> s.title()).toList()).containsExactly("Explorer", "Cautious", "Reward seeker");
        assertThat(view.strategies().stream().allMatch(s -> !s.description().isBlank())).isTrue();
        assertThat(view.weightStep()).isEqualTo(0.05);
        assertThat(view.cta()).isNull();
        assertThat(view.scoring().collisionPenalty()).isEqualTo(12.0);

        String json = JsonMapper.builder().build().writeValueAsString(view);
        assertThat(json).doesNotContain("\"challengeSeed\"", "\"reward\"", "\"learningRate\"");
        // red when weightsEditable is always true, or when a hidden number is added to the view
    }

    @Test
    @DisplayName("T64 worldView passes a manifest's call to action through to the client view")
    void worldView_passesCtaThrough() {
        ManifestBuilder builder = ManifestBuilder.from(world.manifest());
        builder.cta = new CtaConfig("Learn more", "Visit the course page.", "https://example.org/course");
        DelegatingWorld withCta = new DelegatingWorld(world, builder.build(), "");
        DefaultWorldConfigService ctaService =
                new DefaultWorldConfigService(new WorldTestSupport.FixedRegistry(withCta, List.of(withCta.manifest())));

        WorldViewDto view = ctaService.worldView("robotics", "1.1.0");

        assertThat(view.cta()).isNotNull();
        assertThat(view.cta().title()).isEqualTo("Learn more");
        assertThat(view.cta().text()).isEqualTo("Visit the course page.");
        assertThat(view.cta().url()).isEqualTo("https://example.org/course");
        // red when the mapper drops the cta (always null)
    }
}
