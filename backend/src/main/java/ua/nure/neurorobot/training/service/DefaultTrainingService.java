package ua.nure.neurorobot.training.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.events.api.TrainingStarted;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.participants.service.CommandOutcome;
import ua.nure.neurorobot.participants.service.ParticipantStateService;
import ua.nure.neurorobot.participants.service.PlayerCommand;
import ua.nure.neurorobot.participants.service.PlayerCommandExecutor;
import ua.nure.neurorobot.participants.service.PlayerContext;
import ua.nure.neurorobot.sessions.service.GuardResult;
import ua.nure.neurorobot.sessions.service.SessionStateMachine;
import ua.nure.neurorobot.training.dto.TrainRequest;
import ua.nure.neurorobot.training.dto.TrainResponse;
import ua.nure.neurorobot.training.dto.TrainingEpisodeDto;
import ua.nure.neurorobot.training.dto.TrainingJobDto;
import ua.nure.neurorobot.training.dto.TrainingJobStatus;
import ua.nure.neurorobot.training.model.TrainingJob;
import ua.nure.neurorobot.training.repository.TrainingEpisodeSummaryRepository;
import ua.nure.neurorobot.training.repository.TrainingJobRepository;
import ua.nure.neurorobot.wallet.service.PackPurchase;
import ua.nure.neurorobot.wallet.service.TrainingPackSales;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.StrategyProfile;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;
import ua.nure.neurorobot.worlds.service.WorldConfigService;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

/**
 * Training routes of a participant. Starting is one player command: it buys the pack and queues the job in the same
 * transaction, so a failed buy or a refused job leaves neither a charge nor a row.
 */
@Service
public class DefaultTrainingService implements TrainingService {

    private static final String START_COMMAND = "START_TRAINING";
    private static final String ONE_ACTIVE_CONSTRAINT = "uq_one_active_training_per_player";

    private final PlayerCommandExecutor executor;
    private final SessionStateMachine stateMachine;
    private final WorldConfigService worldConfig;
    private final WorldRegistry worlds;
    private final TrainingPackSales packSales;
    private final ParticipantStateService participants;
    private final TrainingJobRepository jobs;
    private final TrainingEpisodeSummaryRepository episodes;
    private final ApplicationEventPublisher events;
    private final JobQueueSignal queueSignal;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    /**
     * @param executor     player command pipeline
     * @param stateMachine session guards
     * @param worldConfig  stage definitions
     * @param worlds       installed worlds
     * @param packSales    buys the training pack
     * @param participants sets the participant's active job
     * @param jobs         job rows
     * @param episodes     episode rows
     * @param events       application events
     * @param queueSignal  wakes the worker pool
     * @param jsonMapper   application mapper (Jackson 3)
     * @param clock        application clock
     */
    DefaultTrainingService(PlayerCommandExecutor executor, SessionStateMachine stateMachine, WorldConfigService worldConfig,
            WorldRegistry worlds, TrainingPackSales packSales, ParticipantStateService participants, TrainingJobRepository jobs,
            TrainingEpisodeSummaryRepository episodes, ApplicationEventPublisher events, JobQueueSignal queueSignal,
            JsonMapper jsonMapper, Clock clock) {
        this.executor = executor;
        this.stateMachine = stateMachine;
        this.worldConfig = worldConfig;
        this.worlds = worlds;
        this.packSales = packSales;
        this.participants = participants;
        this.jobs = jobs;
        this.episodes = episodes;
        this.events = events;
        this.queueSignal = queueSignal;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    @Override
    public CommandOutcome<TrainResponse> startTraining(UUID participantId, TrainRequest request) {
        PlayerCommand command = new PlayerCommand(participantId, request.commandId(), request.expectedStateVersion(),
                START_COMMAND, request, 202);
        try {
            return executor.execute(command, TrainResponse.class, context -> start(context, request));
        } catch (DataIntegrityViolationException e) {
            if (violates(e, ONE_ACTIVE_CONSTRAINT)) {
                throw new ApiException(ProblemCode.TRAINING_ACTIVE, "A training job of this participant is still unfinished.");
            }
            throw e;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public TrainingJobDto getTrainingJob(UUID participantId, UUID jobId) {
        TrainingJob job = jobs.findByIdAndParticipantId(jobId, participantId)
                .orElseThrow(() -> new ApiException(ProblemCode.TRAINING_JOB_NOT_FOUND, "No training job of yours has this id."));
        List<TrainingEpisodeDto> done = TrainingJobMapper.episodes(episodes.findByIdJobIdOrderByIdEpisodeNoAsc(job.getId()));
        return TrainingJobMapper.toDto(job, done, true);
    }

    private TrainResponse start(PlayerContext context, TrainRequest request) {
        GuardResult guard = stateMachine.canTrain(context.session(), context.activity());
        if (!guard.allowed()) {
            throw new ApiException(ProblemCode.valueOf(guard.reason().name()), "Training is not allowed now: " + guard.reason() + ".");
        }
        int stage = context.activity().stage();
        LevelDefinition level = worldConfig.getStageDefinition(context.worldKey(), context.worldVersion(), stage);
        if (!level.allowedStrategies().contains(request.strategy())) {
            throw new ApiException(ProblemCode.STRATEGY_NOT_ALLOWED, "This strategy is not allowed at this stage.");
        }
        WorldManifest manifest = worlds.get(context.worldKey(), context.worldVersion()).manifest();
        StrategyProfile profile = JobConfigs.strategy(manifest, request.strategy());

        PackPurchase purchase = packSales.buy(context, request.packKey(), request.commandId());
        int episodeCount = Math.min(purchase.episodes(), manifest.trainingLimits().maxEpisodesPerJob());
        JobConfig config = JobConfigs.build(manifest, level, profile, episodeCount);
        Instant now = clock.instant();

        TrainingJob job = new TrainingJob();
        job.setParticipantId(context.participantId());
        job.setStageNo(stage);
        job.setInputModelId(context.currentModelId());
        job.setPackKey(purchase.packKey());
        job.setStrategy(request.strategy());
        job.setStatus(TrainingJobStatus.QUEUED);
        job.setRequestedEpisodes(episodeCount);
        job.setCompletedEpisodes(0);
        job.setCost(purchase.price());
        job.setSeed(TrainingSeeds.forCommand(context.participantId(), request.commandId()));
        job.setConfig(JobConfigs.toJson(config, jsonMapper));
        job.setIdempotencyKey("train:" + request.commandId());
        job.setCreatedAt(now);
        jobs.saveAndFlush(job);

        participants.setActiveTraining(context.participantId(), job.getId());
        events.publishEvent(new TrainingStarted(context.sessionId(), context.participantId(), job.getId(),
                request.strategy().name(), purchase.packKey(), episodeCount, purchase.price(), now));
        queueSignal.jobQueued();
        return new TrainResponse(context.nextStateVersion(), TrainingJobMapper.toDto(job, List.of(), false),
                purchase.balance(), purchase.transaction());
    }

    /** True when the violated constraint, read from the Hibernate cause and never from the message, is {@code name}. */
    private static boolean violates(DataIntegrityViolationException error, String name) {
        for (Throwable cause = error; cause != null; cause = cause.getCause() == cause ? null : cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation && name.equals(violation.getConstraintName())) {
                return true;
            }
        }
        return false;
    }
}
