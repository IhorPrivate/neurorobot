package ua.nure.neurorobot.training.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.ai.TrainingConfig;
import ua.nure.neurorobot.worlds.robotics.RoboticsWorld;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.StrategyProfile;
import ua.nure.neurorobot.worlds.sdk.TrainingDefaults;
import ua.nure.neurorobot.worlds.sdk.TrainingLimits;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/** Row U14: the job configuration. */
class JobConfigsTest {

    private final WorldManifest manifest = new RoboticsWorld().manifest();
    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    @DisplayName("U14 build takes the epsilons of the chosen strategy, the tick limit, defaults and limits; JSON round trip keeps spentMs")
    void U14_build_andRoundTrip() {
        // red when the epsilons are taken from EXPLORER always
        LevelDefinition level = manifest.levels().get(1);
        StrategyProfile cautious = JobConfigs.strategy(manifest, TrainingStrategy.CAUTIOUS);
        StrategyProfile explorer = JobConfigs.strategy(manifest, TrainingStrategy.EXPLORER);
        assertThat(cautious.epsilonStart()).isNotEqualTo(explorer.epsilonStart());

        JobConfig config = JobConfigs.build(manifest, level, cautious, 30);

        TrainingDefaults d = manifest.trainingDefaults();
        TrainingLimits l = manifest.trainingLimits();
        TrainingConfig t = config.training();
        assertThat(config.schemaVersion()).isEqualTo(1);
        assertThat(config.algorithmKey()).isEqualTo(d.algorithmKey());
        assertThat(config.spentMs()).isZero();
        assertThat(t.episodes()).isEqualTo(30);
        assertThat(t.maxStepsPerEpisode()).isEqualTo(level.tickLimit());
        assertThat(t.epsilonStart()).isEqualTo(cautious.epsilonStart());
        assertThat(t.epsilonEnd()).isEqualTo(cautious.epsilonEnd());
        assertThat(t.epsilonDecayFraction()).isEqualTo(cautious.epsilonDecayFraction());
        assertThat(t.learningRate()).isEqualTo(d.learningRate());
        assertThat(t.gamma()).isEqualTo(d.gamma());
        assertThat(t.replayCapacity()).isEqualTo(d.replayCapacity());
        assertThat(t.batchSize()).isEqualTo(d.batchSize());
        assertThat(t.targetSyncEvery()).isEqualTo(d.targetSyncEvery());
        assertThat(t.learnStartTransitions()).isEqualTo(d.learnStartTransitions());
        assertThat(t.huberDelta()).isEqualTo(d.huberDelta());
        assertThat(t.parameterClip()).isEqualTo(d.parameterClip());
        assertThat(t.randomStartEvery()).isEqualTo(d.randomStartEvery());
        assertThat(t.checkpointEveryEpisodes()).isEqualTo(l.checkpointEveryEpisodes());
        assertThat(t.timeLimitMs()).isEqualTo(l.timeLimitMs());

        JobConfig spent = JobConfigs.withSpentMs(config, 1234L);
        JsonNode json = JobConfigs.toJson(spent, mapper);
        assertThat(JobConfigs.fromJson(json, mapper)).isEqualTo(spent);
        assertThat(JobConfigs.fromJson(json, mapper).spentMs()).isEqualTo(1234L);

        TrainingConfig limited = JobConfigs.withTimeLimit(t, 777L);
        assertThat(limited.timeLimitMs()).isEqualTo(777L);
        assertThat(limited.episodes()).isEqualTo(t.episodes());
        assertThat(limited.parameterClip()).isEqualTo(t.parameterClip());

        WorldManifest withoutStrategies = new WorldManifest(manifest.key(), manifest.version(), manifest.title(),
                manifest.description(), manifest.type(), manifest.observations(), manifest.actions(), manifest.levels(),
                manifest.rewardPolicy(), manifest.scoringPolicy(), java.util.List.of(), manifest.economy(), manifest.upgrades(),
                manifest.trainingDefaults(), manifest.trainingLimits(), manifest.weightStep(), manifest.presenterNotes(),
                manifest.cta(), manifest.assets());
        assertThatThrownBy(() -> JobConfigs.strategy(withoutStrategies, TrainingStrategy.CAUTIOUS))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> JobConfigs.fromJson(mapper.readTree("{\"schemaVersion\":\"x\"}"), mapper))
                .isInstanceOf(RuntimeException.class);
    }
}
