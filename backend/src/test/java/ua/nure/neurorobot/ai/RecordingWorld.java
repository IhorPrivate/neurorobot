package ua.nure.neurorobot.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import ua.nure.neurorobot.worlds.sdk.ArchitectureSpec;
import ua.nure.neurorobot.worlds.sdk.EnvironmentState;
import ua.nure.neurorobot.worlds.sdk.Observation;
import ua.nure.neurorobot.worlds.sdk.RunMode;
import ua.nure.neurorobot.worlds.sdk.ScoreResult;
import ua.nure.neurorobot.worlds.sdk.ScoredRun;
import ua.nure.neurorobot.worlds.sdk.StepResult;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/** Delegates to another world and records every episode seed and every step result in call order. */
final class RecordingWorld implements WorldAdapter {

    private final WorldAdapter delegate;
    final List<Long> initialSeeds = new ArrayList<>();
    final List<StepResult> steps = new ArrayList<>();

    RecordingWorld(WorldAdapter delegate) {
        this.delegate = delegate;
    }

    @Override
    public WorldManifest manifest() {
        return delegate.manifest();
    }

    @Override
    public EnvironmentState initialState(long seed, int stage, RunMode mode) {
        initialSeeds.add(seed);
        return delegate.initialState(seed, stage, mode);
    }

    @Override
    public Observation observe(EnvironmentState state) {
        return delegate.observe(state);
    }

    @Override
    public List<String> availableActions(EnvironmentState state) {
        return delegate.availableActions(state);
    }

    @Override
    public StepResult step(EnvironmentState state, String actionKey) {
        StepResult result = delegate.step(state, actionKey);
        steps.add(result);
        return result;
    }

    @Override
    public long createChallengeSeed(long sessionSeed, int stage, int attemptNo) {
        return delegate.createChallengeSeed(sessionSeed, stage, attemptNo);
    }

    @Override
    public ScoreResult score(ScoredRun run) {
        return delegate.score(run);
    }

    @Override
    public void validateArchitecture(ArchitectureSpec architecture, int stage) {
        delegate.validateArchitecture(architecture, stage);
    }

    @Override
    public int theoreticalMinTicks(long seed, int stage) {
        return delegate.theoreticalMinTicks(seed, stage);
    }

    @Override
    public Map<String, Object> scene(long seed, int stage) {
        return delegate.scene(seed, stage);
    }

    @Override
    public String environmentDigest(long seed, int stage) {
        return delegate.environmentDigest(seed, stage);
    }

    @Override
    public List<String> collectedRewardIds(EnvironmentState state) {
        return delegate.collectedRewardIds(state);
    }
}
