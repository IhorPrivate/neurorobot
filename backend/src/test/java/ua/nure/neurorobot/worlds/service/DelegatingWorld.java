package ua.nure.neurorobot.worlds.service;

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

/**
 * Test helper: an adapter that behaves like another one but reports its own manifest and an environment digest with
 * a suffix, so a test can register "another world" or "a changed world" without writing a second engine.
 */
final class DelegatingWorld implements WorldAdapter {

    private final WorldAdapter delegate;
    private final WorldManifest manifest;
    private final String digestSuffix;
    private final String fixedDigest;

    DelegatingWorld(WorldAdapter delegate, WorldManifest manifest, String digestSuffix) {
        this(delegate, manifest, digestSuffix, null);
    }

    /** With a fixed digest the adapter never hashes anything itself. */
    DelegatingWorld(WorldAdapter delegate, WorldManifest manifest, String digestSuffix, String fixedDigest) {
        this.delegate = delegate;
        this.manifest = manifest;
        this.digestSuffix = digestSuffix;
        this.fixedDigest = fixedDigest;
    }

    @Override
    public WorldManifest manifest() {
        return manifest;
    }

    @Override
    public EnvironmentState initialState(long seed, int stage, RunMode mode) {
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
        return delegate.step(state, actionKey);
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
        return (fixedDigest != null ? fixedDigest : delegate.environmentDigest(seed, stage)) + digestSuffix;
    }

    @Override
    public List<String> collectedRewardIds(EnvironmentState state) {
        return delegate.collectedRewardIds(state);
    }
}
