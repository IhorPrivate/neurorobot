package ua.nure.neurorobot.worlds.sdk;

import java.util.List;
import java.util.Map;

/**
 * A thematic world. Implementations are stateless, thread-safe and deterministic: the same arguments always
 * give the same result, on every machine. No clock, no unseeded randomness, no I/O.
 */
public interface WorldAdapter {

    /** The declaration of this world and version. */
    WorldManifest manifest();

    /**
     * Start state of a run.
     *
     * @param seed  SCORED: the challenge seed of the level; TRAINING: a per-episode seed (it may choose the start pose)
     * @param stage 1-based stage number
     * @param mode  TRAINING or SCORED
     */
    EnvironmentState initialState(long seed, int stage, RunMode mode);

    /** Sensor values of a state, for every observation key of the manifest. */
    Observation observe(EnvironmentState state);

    /** Action keys that may be chosen in a state, in manifest order; never empty before the end. */
    List<String> availableActions(EnvironmentState state);

    /**
     * Applies one action. Pure: {@code state} is not modified.
     *
     * @throws IllegalArgumentException when the action is not available or the state has ended
     */
    StepResult step(EnvironmentState state, String actionKey);

    /** Seed of the scored variant for a session, stage and attempt number (1..3). Equal for all participants. */
    long createChallengeSeed(long sessionSeed, int stage, int attemptNo);

    /** Rating of a finished scored run by the manifest's scoring policy. */
    ScoreResult score(ScoredRun run);

    /**
     * Checks a requested topology against the level.
     *
     * @throws WorldRuleViolationException with rule {@code ARCHITECTURE_NOT_ALLOWED}
     */
    void validateArchitecture(ArchitectureSpec architecture, int stage);

    /** Fewest ticks in which the goal of the scored variant can be reached without any mistake. */
    int theoreticalMinTicks(long seed, int stage);

    /** JSON-compatible render data of the scored variant (map layout, start, goal); no hidden information. */
    Map<String, Object> scene(long seed, int stage);

    /** Hex SHA-256 over the canonical form of the variant and the rules version; stored with every attempt. */
    String environmentDigest(long seed, int stage);

    /** Stable ids of currency-bearing items collected so far in a run (bonus cells), for the wallet rules. */
    List<String> collectedRewardIds(EnvironmentState state);
}
