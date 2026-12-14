package ua.nure.neurorobot.training;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.Mockito;
import org.mockito.invocation.Invocation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.ai.DqnTrainer;
import ua.nure.neurorobot.ai.EpisodeSummary;
import ua.nure.neurorobot.ai.LearningAlgorithm;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.ai.ParameterTensor;
import ua.nure.neurorobot.ai.TrainingCheckpoint;
import ua.nure.neurorobot.ai.TrainingConfig;
import ua.nure.neurorobot.ai.TrainingListener;
import ua.nure.neurorobot.models.service.ModelQuery;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;
import ua.nure.neurorobot.training.dto.TrainingEpisodeDto;
import ua.nure.neurorobot.training.repository.TrainingJobRepository;
import ua.nure.neurorobot.training.service.JobConfig;
import ua.nure.neurorobot.training.service.JobConfigs;
import ua.nure.neurorobot.training.service.JobFinaliser;
import ua.nure.neurorobot.training.service.JobStore;
import ua.nure.neurorobot.training.service.TrainingJobMapper;
import ua.nure.neurorobot.worlds.sdk.StrategyProfile;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

/**
 * Base of the training integration tests: the whole application with real sessions, participants, wallet, models and
 * training beans on PostgreSQL. The learning algorithm and the realtime publisher are spies: {@link TrainingGate}
 * drives the first, the second records every message that is published.
 */
public abstract class AbstractTrainingIT extends TrainingItSupport {

    protected static final String DEMO = "train.demo";
    protected static final String SMALL = "train.small";
    protected static final String EXPLORER = "EXPLORER";

    @MockitoSpyBean
    protected LearningAlgorithm algorithm;

    @MockitoSpyBean
    protected RealtimePublisher publisher;

    @Autowired
    protected ua.nure.neurorobot.training.service.TrainingQuery query;

    @Autowired
    protected JobStore jobStore;

    @Autowired
    protected JobFinaliser finaliser;

    @Autowired
    protected TrainingJobRepository jobRepository;

    @Autowired
    protected ModelQuery models;

    @Autowired
    protected WorldRegistry worlds;

    @Autowired
    protected JsonMapper mapper;

    /** Drives the learning algorithm of the running application. */
    protected TrainingGate gate;

    @BeforeEach
    void createGate() {
        gate = new TrainingGate(algorithm);
    }

    @AfterEach
    void openGate() {
        gate.reset();
    }

    /** The messages published for a session whose type starts with the prefix, in publication order. */
    protected List<RealtimeMessage> published(UUID sessionId, String typePrefix) {
        List<RealtimeMessage> found = new ArrayList<>();
        for (Invocation invocation : Mockito.mockingDetails(publisher).getInvocations()) {
            if ("publishAfterCommit".equals(invocation.getMethod().getName())) {
                RealtimeMessage message = invocation.getArgument(0);
                if (sessionId.equals(message.sessionId()) && message.type().startsWith(typePrefix)) {
                    found.add(message);
                }
            }
        }
        return found;
    }

    /** The messages of one participant and one exact type. */
    protected List<RealtimeMessage> published(Player player, String type) {
        return published(player.sessionId(), type).stream()
                .filter(m -> type.equals(m.type()) && player.id().equals(m.participantId())).toList();
    }

    /** What the trainer produces for a job from its input model with the job's own seed, config and strategy. */
    protected record Reference(TrainingCheckpoint checkpoint, List<TrainingEpisodeDto> episodes) {
    }

    /** Runs the real trainer once, uninterrupted, with everything the job row stores. */
    protected Reference reference(UUID jobId, Player player) throws Exception {
        Map<String, Object> row = jobRow(jobId);
        String configText = jdbc.queryForObject("SELECT config::text FROM training_jobs WHERE id = ?", String.class, jobId);
        JobConfig config = JobConfigs.fromJson(mapper.readTree(configText), mapper);
        UUID inputModel = (UUID) row.get("input_model_id");
        long seed = ((Number) row.get("seed")).longValue();
        TrainingStrategy strategy = TrainingStrategy.valueOf((String) row.get("strategy"));
        WorldAdapter world = worlds.get("robotics", "1.0.0");
        StrategyProfile profile = JobConfigs.strategy(world.manifest(), strategy);
        ModelSnapshot input = models.snapshot(player.id(), inputModel);
        List<EpisodeSummary> summaries = new ArrayList<>();
        TrainingConfig training = config.training();
        TrainingCheckpoint checkpoint = new DqnTrainer().train(world, ((Number) row.get("stage_no")).intValue(), input, profile,
                training, seed, null, new TrainingListener() {
                    @Override
                    public void onEpisode(EpisodeSummary summary) {
                        summaries.add(summary);
                    }

                    @Override
                    public void onCheckpoint(TrainingCheckpoint checkpoint) {
                    }
                }, () -> false);
        return new Reference(checkpoint, summaries.stream().map(TrainingJobMapper::episode).toList());
    }

    /** The stored episode rows as the DTOs the API shows. */
    protected List<TrainingEpisodeDto> storedEpisodes(UUID jobId) {
        return episodeRows(jobId).stream().map(r -> new TrainingEpisodeDto(((Number) r.get("episode_no")).intValue(),
                ((Number) r.get("total_reward")).doubleValue(), ((Number) r.get("steps")).intValue(), (Boolean) r.get("success")))
                .toList();
    }

    /** Every weight and bias equal by value (jsonb stores no -0.0, so no bit comparison). */
    protected static void assertSameValues(ModelParameters actual, ModelParameters expected) {
        assertThat(actual.weights()).hasSameSizeAs(expected.weights());
        for (int k = 0; k < expected.weights().size(); k++) {
            ParameterTensor a = actual.weights().get(k);
            ParameterTensor e = expected.weights().get(k);
            assertThat(a.rows()).isEqualTo(e.rows());
            assertThat(a.cols()).isEqualTo(e.cols());
            assertThat(a.values()).hasSameSizeAs(e.values());
            for (int i = 0; i < e.values().length; i++) {
                assertThat(a.values()[i] == e.values()[i]).as("weights[" + k + "][" + i + "] " + a.values()[i] + " vs " + e.values()[i]).isTrue();
            }
            double[] ab = actual.biases().get(k);
            double[] eb = expected.biases().get(k);
            assertThat(ab).hasSameSizeAs(eb);
            for (int i = 0; i < eb.length; i++) {
                assertThat(ab[i] == eb[i]).as("biases[" + k + "][" + i + "]").isTrue();
            }
        }
    }

    /** The parameters of the TRAINED model a job produced. */
    protected ModelParameters outputParameters(UUID jobId, Player player) {
        UUID output = (UUID) jobRow(jobId).get("output_model_id");
        assertThat(output).as("output model of the job").isNotNull();
        return models.snapshot(player.id(), output).parameters();
    }
}
