package ua.nure.neurorobot.training.service;

import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.ai.ModelValidator;
import ua.nure.neurorobot.ai.TrainingCheckpoint;
import ua.nure.neurorobot.events.api.TrainingFinished;
import ua.nure.neurorobot.models.dto.ModelDto;
import ua.nure.neurorobot.models.service.ModelCommands;
import ua.nure.neurorobot.models.service.ModelQuery;
import ua.nure.neurorobot.participants.service.ParticipantStateService;
import ua.nure.neurorobot.participants.service.PlayerContext;
import ua.nure.neurorobot.realtime.service.Audience;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.sessions.service.SessionClock;
import ua.nure.neurorobot.sessions.service.SessionState;
import ua.nure.neurorobot.training.dto.TrainingEpisodeDto;
import ua.nure.neurorobot.training.dto.TrainingFinishedData;
import ua.nure.neurorobot.training.dto.TrainingJobDto;
import ua.nure.neurorobot.training.dto.TrainingJobStatus;
import ua.nure.neurorobot.training.model.TrainingJob;
import ua.nure.neurorobot.training.repository.TrainingEpisodeSummaryRepository;
import ua.nure.neurorobot.training.repository.TrainingJobRepository;
import ua.nure.neurorobot.wallet.dto.WalletTransactionDto;
import ua.nure.neurorobot.wallet.service.TrainingPackSales;

/**
 * Ends a job for good, in one transaction with the participant: decides, appends the TRAINED model or refunds the
 * pack, clears the participant's active job and publishes {@code training.finished}. Lock order: session, participant
 * state (inside {@link ParticipantStateService#mutate}), then the job row.
 */
@Service
public class JobFinaliser {

    private static final Logger LOG = LoggerFactory.getLogger(JobFinaliser.class);

    private final ParticipantStateService state;
    private final TrainingJobRepository jobs;
    private final TrainingEpisodeSummaryRepository episodes;
    private final ModelCommands modelCommands;
    private final ModelQuery models;
    private final ModelValidator validator;
    private final TrainingPackSales packSales;
    private final RealtimePublisher publisher;
    private final ApplicationEventPublisher events;
    private final SessionClock sessionClock;
    private final ObjectProvider<JobQueueSignal> signal;
    private final EntityManager entityManager;
    private final JsonMapper mapper;
    private final Clock clock;

    /**
     * Wires the finaliser.
     *
     * @param state         participant lock and active-job setter
     * @param jobs          job rows
     * @param episodes      episode rows
     * @param modelCommands appends the TRAINED version
     * @param models        reads the current model for the shape check
     * @param validator     shape, range and finiteness checks
     * @param packSales     refunds a failed job
     * @param publisher     realtime events
     * @param events        domain events
     * @param sessionClock  pause arithmetic
     * @param signal        wakes the pool (lazy: the pool depends on this class through the runner)
     * @param entityManager refreshes a locked row
     * @param mapper        reads the job config
     * @param clock         application clock
     */
    public JobFinaliser(ParticipantStateService state, TrainingJobRepository jobs, TrainingEpisodeSummaryRepository episodes,
                        ModelCommands modelCommands, ModelQuery models, ModelValidator validator, TrainingPackSales packSales,
                        RealtimePublisher publisher, ApplicationEventPublisher events, SessionClock sessionClock,
                        ObjectProvider<JobQueueSignal> signal, EntityManager entityManager, JsonMapper mapper, Clock clock) {
        this.state = state;
        this.jobs = jobs;
        this.episodes = episodes;
        this.modelCommands = modelCommands;
        this.models = models;
        this.validator = validator;
        this.packSales = packSales;
        this.publisher = publisher;
        this.events = events;
        this.sessionClock = sessionClock;
        this.signal = signal;
        this.entityManager = entityManager;
        this.mapper = mapper;
        this.clock = clock;
    }

    /**
     * Finalises a job unless it is already final. Joins the caller's transaction when there is one (session events),
     * otherwise opens its own. A refusal of {@code appendTrained} poisons the transaction it ran in, so outside a
     * caller's transaction the whole step is repeated once with the job failed as INTERNAL.
     *
     * @param participantId owner of the job
     * @param jobId         the job
     * @param stop          strongest stop request seen, {@link StopReason#NONE} when none
     * @param error         failure of the last {@code train} call
     */
    public void finalise(UUID participantId, UUID jobId, StopReason stop, TrainError error) {
        boolean joined = TransactionSynchronizationManager.isActualTransactionActive();
        try {
            state.mutate(participantId, ctx -> apply(ctx, jobId, stop, error, false));
        } catch (AppendRejected e) {
            if (joined) {
                throw e;
            }
            LOG.warn("Training job {} produced a model that was refused; failing it", jobId);
            state.mutate(participantId, ctx -> apply(ctx, jobId, stop, error, true));
        }
    }

    private Void apply(PlayerContext ctx, UUID jobId, StopReason stop, TrainError error, boolean forceInternal) {
        Optional<TrainingJob> locked = jobs.lockById(jobId);
        locked.ifPresent(entityManager::refresh);
        if (locked.isEmpty() || !locked.get().getParticipantId().equals(ctx.participantId()) || isFinal(locked.get().getStatus())) {
            return null;
        }
        TrainingJob job = locked.get();
        SessionState session = ctx.session();
        JobOutcome outcome = JobSettlement.decide(new SettlementFacts(session.status(), session.stage(),
                sessionClock.canAdvance(session), job.getStageNo(), job.getRequestedEpisodes(), job.getCompletedEpisodes(),
                stop, error));
        if (!outcome.isFinal()) {
            job.setStatus(outcome.status());
            jobs.save(job);
            JobQueueSignal pool = signal.getIfAvailable();
            if (pool != null && outcome.status() == TrainingJobStatus.QUEUED) {
                pool.jobQueued();
            }
            return null;
        }

        TrainingJobStatus status = outcome.status();
        String errorCode = outcome.errorCode();
        boolean refund = outcome.refund();
        UUID outputModelId = null;
        if (outcome.appendModel()) {
            if (forceInternal || !modelAcceptable(ctx, job)) {
                status = TrainingJobStatus.FAILED;
                errorCode = "INTERNAL";
                refund = true;
            } else {
                outputModelId = append(ctx.participantId(), jobId, job.getCheckpoint()).id();
            }
        }
        int refundedAmount = 0;
        int walletBalance = ctx.walletBalance();
        if (refund) {
            WalletTransactionDto refunded = packSales.refund(ctx.participantId(), jobId, job.getCost());
            if (refunded != null) {
                refundedAmount = Math.abs(refunded.amount());
                walletBalance = refunded.balanceAfter();
            }
        }
        job.setStatus(status);
        job.setErrorCode(errorCode);
        job.setOutputModelId(outputModelId);
        job.setFinishedAt(clock.instant());
        // a final job is never resumed; its trainer state (about 150 to 200 KB) would only be loaded by every read
        job.setCheckpoint(null);
        jobs.save(job);
        state.setActiveTraining(ctx.participantId(), null);
        events.publishEvent(new TrainingFinished(ctx.sessionId(), ctx.participantId(), jobId, status.name(),
                job.getCompletedEpisodes(), outputModelId, clock.instant()));
        List<TrainingEpisodeDto> stored = TrainingJobMapper.episodes(episodes.findByIdJobIdOrderByIdEpisodeNoAsc(jobId));
        TrainingJobDto dto = TrainingJobMapper.toDto(job, stored, false);
        publisher.publishAfterCommit(new RealtimeMessage(ctx.sessionId(), EnumSet.of(Audience.PLAYER, Audience.ADMIN),
                ctx.participantId(), "training.finished",
                new TrainingFinishedData(ctx.participantId(), ctx.nextStateVersion(), dto, refundedAmount, walletBalance)));
        return null;
    }

    /** Same checks as the model store, run first so that a bad result never reaches the transactional port. */
    private boolean modelAcceptable(PlayerContext ctx, TrainingJob job) {
        TrainingCheckpoint checkpoint = job.getCheckpoint();
        if (checkpoint == null || ctx.currentModelId() == null) {
            return false;
        }
        try {
            ModelSnapshot current = models.snapshot(ctx.participantId(), ctx.currentModelId());
            double clip = JobConfigs.fromJson(job.getConfig(), mapper).training().parameterClip();
            validator.validateDimensions(current.architecture(), checkpoint.parameters());
            validator.validateFinite(checkpoint.parameters());
            validator.validateRanges(checkpoint.parameters(), clip);
            return true;
        } catch (IllegalArgumentException e) {
            LOG.warn("Training job {} has a model that does not fit: {}", job.getId(), e.getClass().getSimpleName());
            return false;
        }
    }

    private ModelDto append(UUID participantId, UUID jobId, TrainingCheckpoint checkpoint) {
        try {
            return modelCommands.appendTrained(participantId, jobId, checkpoint.parameters());
        } catch (IllegalArgumentException e) {
            throw new AppendRejected(e);
        }
    }

    private static boolean isFinal(TrainingJobStatus status) {
        return status == TrainingJobStatus.COMPLETED || status == TrainingJobStatus.FAILED
                || status == TrainingJobStatus.CANCELLED;
    }

    /** The model port refused the parameters; its transaction is marked rollback-only, so the step must be redone. */
    private static final class AppendRejected extends RuntimeException {
        private static final long serialVersionUID = 1L;

        AppendRejected(Throwable cause) {
            super("appendTrained refused the parameters", cause);
        }
    }
}
