package ua.nure.neurorobot.ai;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import ua.nure.neurorobot.worlds.sdk.ActionKey;
import ua.nure.neurorobot.worlds.sdk.EnvironmentState;
import ua.nure.neurorobot.worlds.sdk.ObservationKey;
import ua.nure.neurorobot.worlds.sdk.RunMode;
import ua.nure.neurorobot.worlds.sdk.StepResult;
import ua.nure.neurorobot.worlds.sdk.StrategyProfile;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;

/**
 * Deep Q-learning with a replay buffer, a target network, Huber loss and parameter clipping. Deterministic:
 * all randomness comes from one {@link SeededRandom} whose state is part of the checkpoint.
 */
public final class DqnTrainer implements LearningAlgorithm {

    private final LongSupplier nanoTime;

    /** Trainer that measures the time limit with {@link System#nanoTime()}. */
    public DqnTrainer() {
        this(System::nanoTime);
    }

    /**
     * Trainer with an injected clock.
     *
     * @param nanoTime monotonic clock in nanoseconds
     */
    DqnTrainer(LongSupplier nanoTime) {
        this.nanoTime = nanoTime;
    }

    @Override
    public String key() {
        return "dqn-simple";
    }

    @Override
    public TrainingCheckpoint train(
            WorldAdapter world,
            int stage,
            ModelSnapshot model,
            StrategyProfile strategy,
            TrainingConfig config,
            long seed,
            TrainingCheckpoint resumeFrom,
            TrainingListener listener,
            BooleanSupplier stopRequested) {
        validate(config);
        long start = nanoTime.getAsLong();
        ModelArchitecture arch;
        NetworkParams online;
        NetworkParams target;
        SeededRandom rng;
        ReplayBuffer replay;
        long stepCount;
        int done;
        if (resumeFrom == null) {
            arch = model.architecture();
            DenseModelValidator validator = new DenseModelValidator();
            validator.validateDimensions(arch, model.parameters());
            validator.validateFinite(model.parameters());
            validator.validateRanges(model.parameters(), config.parameterClip());
            checkKeys(world, arch);
            online = NetworkParams.of(arch, model.parameters());
            target = online.copy();
            rng = new SeededRandom(seed);
            replay = new ReplayBuffer(config.replayCapacity());
            stepCount = 0;
            done = 0;
        } else {
            arch = resumeFrom.architecture();
            if (resumeFrom.completedEpisodes() < 0 || resumeFrom.completedEpisodes() > config.episodes()) {
                throw new IllegalArgumentException("checkpoint completedEpisodes is outside 0.." + config.episodes());
            }
            DenseModelValidator validator = new DenseModelValidator();
            validator.validateDimensions(arch, resumeFrom.parameters());
            validator.validateFinite(resumeFrom.parameters());
            validator.validateRanges(resumeFrom.parameters(), config.parameterClip());
            checkKeys(world, arch);
            online = NetworkParams.of(arch, resumeFrom.parameters());
            DecodedTrainerState st = TrainerStateCodec.decode(resumeFrom.trainerState(), arch);
            target = st.target();
            replay = st.replay();
            stepCount = st.stepCount();
            rng = SeededRandom.restore(resumeFrom.prngState());
            done = resumeFrom.completedEpisodes();
        }
        List<String> keys = arch.observationKeys();
        int top = arch.layers().size() - 1;
        int episodes = config.episodes();
        int lastEmitted = -1;

        for (int e = done; e < episodes; e++) {
            long seed53 = rng.nextSeed53();
            boolean random = config.randomStartEvery() > 0
                    && e % config.randomStartEvery() == config.randomStartEvery() - 1;
            EnvironmentState state =
                    world.initialState(random ? (seed53 == 0 ? 1L : seed53) : 0L, stage, RunMode.TRAINING);
            double epsilon = config.epsilonStart()
                    + (config.epsilonEnd() - config.epsilonStart())
                            * Math.min(1.0, e / Math.max(1.0, config.epsilonDecayFraction() * episodes));
            double total = 0.0;
            int steps = 0;
            boolean success = false;
            for (int t = 0; t < config.maxStepsPerEpisode(); t++) {
                double[] x = world.observe(state).select(keys);
                List<String> avail = world.availableActions(state);
                double u = rng.nextDouble();
                int action;
                if (u < epsilon) {
                    action = arch.actionKeys().indexOf(avail.get(rng.nextInt(avail.size())));
                } else {
                    action = new DenseNetwork().chooseAction(online.forward(x).a()[top], arch.actionKeys(), avail);
                }
                StepResult res = world.step(state, arch.actionKeys().get(action));
                double r = world.manifest().rewardPolicy().reward(res.outcomes(), strategy);
                if (!Double.isFinite(r)) {
                    throw new ArithmeticException("non-finite reward");
                }
                double[] x2 = world.observe(res.nextState()).select(keys);
                boolean terminal = res.done() && !"TICK_LIMIT".equals(res.endReason());
                replay.add(new Transition(x, action, r, x2, terminal));
                stepCount++;
                if (replay.size() >= Math.max(config.batchSize(), config.learnStartTransitions())) {
                    Gradients g = DqnUpdate.gradients(
                            online,
                            target,
                            replay.sample(config.batchSize(), rng),
                            config.gamma(),
                            config.huberDelta());
                    DqnUpdate.apply(online, g, config.learningRate(), config.parameterClip());
                }
                if (stepCount % config.targetSyncEvery() == 0) {
                    target = online.copy();
                }
                total += r;
                if (!Double.isFinite(total)) {
                    throw new ArithmeticException("non-finite episode reward");
                }
                steps++;
                state = res.nextState();
                success = res.success();
                if (res.done()) {
                    break;
                }
            }
            done = e + 1;
            listener.onEpisode(new EpisodeSummary(done, total, steps, success, epsilon));
            if (done % config.checkpointEveryEpisodes() == 0) {
                listener.onCheckpoint(checkpoint(arch, online, target, replay, stepCount, done, rng));
                lastEmitted = done;
            }
            long elapsedMs = (nanoTime.getAsLong() - start) / 1_000_000;
            if (stopRequested.getAsBoolean() || elapsedMs >= config.timeLimitMs()) {
                break;
            }
        }
        TrainingCheckpoint last = checkpoint(arch, online, target, replay, stepCount, done, rng);
        if (lastEmitted != done) {
            listener.onCheckpoint(last);
        }
        return last;
    }

    private static TrainingCheckpoint checkpoint(
            ModelArchitecture arch,
            NetworkParams online,
            NetworkParams target,
            ReplayBuffer replay,
            long stepCount,
            int done,
            SeededRandom rng) {
        return new TrainingCheckpoint(
                arch,
                online.toParameters(arch.schemaVersion()),
                TrainerStateCodec.encode(target, replay, stepCount),
                done,
                rng.state());
    }

    private static void checkKeys(WorldAdapter world, ModelArchitecture arch) {
        List<String> known = world.manifest().observations().stream().map(ObservationKey::key).toList();
        for (String k : arch.observationKeys()) {
            if (!known.contains(k)) {
                throw new IllegalArgumentException("unknown observation key " + k);
            }
        }
        List<String> actions = world.manifest().actions().stream().map(ActionKey::key).toList();
        for (String k : arch.actionKeys()) {
            if (!actions.contains(k)) {
                throw new IllegalArgumentException("unknown action key " + k);
            }
        }
        for (String k : actions) {
            if (!arch.actionKeys().contains(k)) {
                throw new IllegalArgumentException("model lacks the manifest action " + k);
            }
        }
    }

    private static void validate(TrainingConfig c) {
        require(c.episodes() >= 1, "episodes");
        require(c.maxStepsPerEpisode() >= 1, "maxStepsPerEpisode");
        require(Double.isFinite(c.learningRate()) && c.learningRate() > 0, "learningRate");
        require(c.gamma() >= 0 && c.gamma() <= 1, "gamma");
        require(c.epsilonEnd() >= 0 && c.epsilonEnd() <= c.epsilonStart() && c.epsilonStart() <= 1, "epsilon");
        require(c.epsilonDecayFraction() >= 0 && c.epsilonDecayFraction() <= 1, "epsilonDecayFraction");
        require(c.batchSize() >= 1, "batchSize");
        require(c.replayCapacity() >= c.batchSize(), "replayCapacity");
        require(c.targetSyncEvery() >= 1, "targetSyncEvery");
        require(c.learnStartTransitions() >= 0, "learnStartTransitions");
        require(Double.isFinite(c.huberDelta()) && c.huberDelta() > 0, "huberDelta");
        require(Double.isFinite(c.parameterClip()) && c.parameterClip() > 0, "parameterClip");
        require(c.randomStartEvery() >= 0, "randomStartEvery");
        require(c.checkpointEveryEpisodes() >= 1, "checkpointEveryEpisodes");
        require(c.timeLimitMs() >= 1, "timeLimitMs");
    }

    private static void require(boolean ok, String field) {
        if (!ok) {
            throw new IllegalArgumentException("invalid training config: " + field);
        }
    }
}
