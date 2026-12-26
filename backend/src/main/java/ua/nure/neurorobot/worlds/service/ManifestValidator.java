package ua.nure.neurorobot.worlds.service;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import ua.nure.neurorobot.worlds.sdk.ActionKey;
import ua.nure.neurorobot.worlds.sdk.EconomyPolicy;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.ObservationKey;
import ua.nure.neurorobot.worlds.sdk.OutcomeRule;
import ua.nure.neurorobot.worlds.sdk.ScoringPolicy;
import ua.nure.neurorobot.worlds.sdk.StrategyProfile;
import ua.nure.neurorobot.worlds.sdk.TrainingDefaults;
import ua.nure.neurorobot.worlds.sdk.TrainingLimits;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;
import ua.nure.neurorobot.worlds.sdk.UpgradeDefinition;
import ua.nure.neurorobot.worlds.sdk.UpgradeKind;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/** Rules a manifest must satisfy to be installed (patterns and ranges of the REST contract, plus references). */
final class ManifestValidator {

    private static final Pattern WORLD_KEY = Pattern.compile("^[a-z][a-z0-9-]{1,63}$");
    private static final Pattern VERSION = Pattern.compile("^\\d+\\.\\d+\\.\\d+$");
    private static final Pattern OBSERVATION_KEY = Pattern.compile("^[a-z][a-z0-9_]{1,39}$");
    private static final Pattern ACTION_KEY = Pattern.compile("^[A-Z][A-Z0-9_]{1,39}$");
    private static final Pattern UPGRADE_KEY = Pattern.compile("^[a-z][a-z0-9._-]{1,79}$");
    private static final Pattern SELECTOR = Pattern.compile("^(w:(\\d+|\\*):(\\d+|\\*):(\\d+|\\*)|b:(\\d+|\\*):(\\d+|\\*))$");
    private static final long MAX_SEED = 9_007_199_254_740_991L;
    private static final double SUM_TOLERANCE = 1e-9;
    private static final int MIN_LEVELS = 2;
    private static final int MAX_LEVELS = 5;
    private static final int MAX_UPGRADES = 32;
    private static final int MAX_PRICE = 100_000;
    private static final int MAX_PURCHASES_PER_STAGE = 100;

    private final List<String> violations = new ArrayList<>();

    private ManifestValidator() {
    }

    /**
     * @param manifest manifest to check
     * @return every violation found, empty when the manifest is valid
     */
    static List<String> violations(WorldManifest manifest) {
        ManifestValidator validator = new ManifestValidator();
        if (manifest == null) {
            validator.violations.add("manifest is null");
        } else {
            validator.check(manifest);
        }
        return List.copyOf(validator.violations);
    }

    private void check(WorldManifest m) {
        text("key", m.key(), 64);
        if (m.key() != null && !WORLD_KEY.matcher(m.key()).matches()) {
            violations.add("key must match " + WORLD_KEY.pattern());
        }
        text("version", m.version(), 32);
        if (m.version() != null && !VERSION.matcher(m.version()).matches()) {
            violations.add("version must match MAJOR.MINOR.PATCH");
        }
        text("title", m.title(), 80);
        text("description", m.description(), 400);
        require(m.type() != null, "type is required");
        require(m.presenterNotes() != null, "presenterNotes is required");
        require(m.assets() != null, "assets is required");
        if (m.cta() != null) {
            text("cta.title", m.cta().title(), 80);
            text("cta.text", m.cta().text(), 400);
            text("cta.url", m.cta().url(), 300);
        }
        finite("weightStep", m.weightStep());
        require(m.weightStep() > 0 && m.weightStep() <= 1, "weightStep must be in (0, 1]");

        Map<String, ObservationKey> observations = observations(m.observations());
        actions(m.actions());
        TrainingLimits limits = m.trainingLimits();
        limits(limits);
        int maxEpisodes = limits == null ? 0 : limits.maxEpisodesPerJob();
        Map<String, UpgradeDefinition> upgrades = upgrades(m.upgrades(), observations, maxEpisodes, m.levels() == null ? 0 : m.levels().size());
        Set<TrainingStrategy> profiled = strategies(m.strategies());
        levels(m.levels(), observations, upgrades, profiled);
        rewards(m);
        scoring(m.scoringPolicy());
        economy(m.economy());
        defaults(m.trainingDefaults());
    }

    private Map<String, ObservationKey> observations(List<ObservationKey> list) {
        Map<String, ObservationKey> byKey = new java.util.LinkedHashMap<>();
        if (list == null || list.isEmpty() || list.size() > 16) {
            violations.add("observations must hold 1..16 entries");
            return byKey;
        }
        for (ObservationKey o : list) {
            if (o == null) {
                violations.add("observations holds a null entry");
                continue;
            }
            if (o.key() == null || !OBSERVATION_KEY.matcher(o.key()).matches()) {
                violations.add("observation key must match " + OBSERVATION_KEY.pattern() + ": " + o.key());
            } else if (byKey.put(o.key(), o) != null) {
                violations.add("duplicate observation key " + o.key());
            }
            text("observation " + o.key() + " title", o.title(), 60);
            text("observation " + o.key() + " description", o.description(), 200);
            finite("observation " + o.key() + " min", o.min());
            finite("observation " + o.key() + " max", o.max());
            require(o.min() >= -1 && o.max() <= 1 && o.min() <= o.max(), "observation " + o.key() + " needs -1 <= min <= max <= 1");
        }
        return byKey;
    }

    private void actions(List<ActionKey> list) {
        if (list == null || list.size() < 2 || list.size() > 8) {
            violations.add("actions must hold 2..8 entries");
            return;
        }
        Set<String> seen = new HashSet<>();
        for (ActionKey a : list) {
            if (a == null) {
                violations.add("actions holds a null entry");
                continue;
            }
            if (a.key() == null || !ACTION_KEY.matcher(a.key()).matches()) {
                violations.add("action key must match " + ACTION_KEY.pattern() + ": " + a.key());
            } else if (!seen.add(a.key())) {
                violations.add("duplicate action key " + a.key());
            }
            text("action " + a.key() + " title", a.title(), 60);
            text("action " + a.key() + " description", a.description(), 200);
        }
    }

    private void limits(TrainingLimits l) {
        if (l == null) {
            violations.add("trainingLimits is required");
            return;
        }
        require(l.maxEpisodesPerJob() >= 1 && l.maxEpisodesPerJob() <= 500, "trainingLimits.maxEpisodesPerJob must be in 1..500");
        require(l.timeLimitMs() >= 1, "trainingLimits.timeLimitMs must be >= 1");
        require(l.progressEveryEpisodes() >= 1, "trainingLimits.progressEveryEpisodes must be >= 1");
        require(l.checkpointEveryEpisodes() >= 1, "trainingLimits.checkpointEveryEpisodes must be >= 1");
    }

    private Map<String, UpgradeDefinition> upgrades(List<UpgradeDefinition> list, Map<String, ObservationKey> observations,
            int maxEpisodes, int levelCount) {
        Map<String, UpgradeDefinition> byKey = new java.util.LinkedHashMap<>();
        if (list == null) {
            violations.add("upgrades is required");
            return byKey;
        }
        require(list.size() <= MAX_UPGRADES, "upgrades must hold at most " + MAX_UPGRADES + " entries");
        for (UpgradeDefinition u : list) {
            if (u == null) {
                violations.add("upgrades holds a null entry");
                continue;
            }
            if (u.key() == null || u.key().isBlank()) {
                violations.add("upgrade key is required");
            } else if (!UPGRADE_KEY.matcher(u.key()).matches()) {
                violations.add("upgrade key must match " + UPGRADE_KEY.pattern() + ": " + u.key());
            } else if (byKey.put(u.key(), u) != null) {
                violations.add("duplicate upgrade key " + u.key());
            }
            String name = "upgrade " + u.key();
            text(name + " title", u.title(), 60);
            text(name + " description", u.description(), 300);
            require(u.price() >= 0 && u.price() <= MAX_PRICE, name + " price must be in 0.." + MAX_PRICE);
            if (u.stages() == null || u.stages().isEmpty()) {
                violations.add(name + " must be sold at some stage");
            } else {
                for (Integer stage : u.stages()) {
                    require(stage != null && stage >= 1 && stage <= levelCount, name + " is sold at a stage outside the levels: " + stage);
                }
            }
            require(u.maxPurchasesPerStage() == null
                    || (u.maxPurchasesPerStage() >= 1 && u.maxPurchasesPerStage() <= MAX_PURCHASES_PER_STAGE),
                    name + " maxPurchasesPerStage must be in 1.." + MAX_PURCHASES_PER_STAGE);
            if (u.kind() == UpgradeKind.TRAINING_PACK) {
                require(u.episodes() != null && u.episodes() >= 1 && u.episodes() <= maxEpisodes,
                        name + " episodes must be in 1..maxEpisodesPerJob");
                require(u.observationKey() == null, name + " is a training pack and has no observation key");
            } else if (u.kind() == UpgradeKind.SENSOR) {
                ObservationKey target = u.observationKey() == null ? null : observations.get(u.observationKey());
                require(target != null, name + " names an unknown observation key " + u.observationKey());
                require(target == null || !target.base(), name + " must name a non-base observation key");
                require(u.episodes() == null, name + " is a sensor and has no episodes");
            } else {
                violations.add(name + " has no kind");
            }
        }
        return byKey;
    }

    private Set<TrainingStrategy> strategies(List<StrategyProfile> list) {
        Set<TrainingStrategy> seen = EnumSet.noneOf(TrainingStrategy.class);
        if (list == null) {
            violations.add("strategies is required");
            return seen;
        }
        for (StrategyProfile s : list) {
            if (s == null || s.strategy() == null) {
                violations.add("strategies holds an entry without a strategy");
                continue;
            }
            String name = "strategy " + s.strategy();
            if (!seen.add(s.strategy())) {
                violations.add("duplicate profile of " + name);
            }
            text(name + " title", s.title(), 60);
            text(name + " description", s.description(), 300);
            finite(name + " epsilonStart", s.epsilonStart());
            finite(name + " epsilonEnd", s.epsilonEnd());
            finite(name + " epsilonDecayFraction", s.epsilonDecayFraction());
            require(s.epsilonEnd() >= 0 && s.epsilonEnd() <= s.epsilonStart() && s.epsilonStart() <= 1,
                    name + " needs 0 <= epsilonEnd <= epsilonStart <= 1");
            require(s.epsilonDecayFraction() >= 0 && s.epsilonDecayFraction() <= 1, name + " epsilonDecayFraction must be in 0..1");
            finite(name + " collisionMultiplier", s.collisionMultiplier());
            finite(name + " dangerMultiplier", s.dangerMultiplier());
            finite(name + " bonusMultiplier", s.bonusMultiplier());
            require(s.collisionMultiplier() >= 0 && s.dangerMultiplier() >= 0 && s.bonusMultiplier() >= 0,
                    name + " multipliers must be >= 0");
        }
        for (TrainingStrategy strategy : TrainingStrategy.values()) {
            require(seen.contains(strategy), "no profile for strategy " + strategy);
        }
        return seen;
    }

    private void levels(List<LevelDefinition> list, Map<String, ObservationKey> observations,
            Map<String, UpgradeDefinition> upgrades, Set<TrainingStrategy> profiled) {
        if (list == null || list.size() < MIN_LEVELS || list.size() > MAX_LEVELS) {
            violations.add("levels must hold " + MIN_LEVELS + ".." + MAX_LEVELS + " entries");
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            LevelDefinition l = list.get(i);
            if (l == null) {
                violations.add("levels holds a null entry");
                continue;
            }
            String name = "level " + (i + 1);
            require(l.stageNo() == i + 1, name + " must have stageNo " + (i + 1));
            text(name + " name", l.name(), 60);
            require(l.maxAttempts() >= 1 && l.maxAttempts() <= 3, name + " maxAttempts must be in 1..3");
            require(l.tickLimit() >= 1 && l.tickLimit() <= 500, name + " tickLimit must be in 1..500");
            require(l.tickIntervalMs() >= 50 && l.tickIntervalMs() <= 2000, name + " tickIntervalMs must be in 50..2000");
            require(l.challengeSeed() >= 0 && l.challengeSeed() <= MAX_SEED, name + " challengeSeed must be in 0..2^53-1");
            if (l.baseObservationKeys() == null || l.baseObservationKeys().isEmpty() || l.baseObservationKeys().size() > 16) {
                violations.add(name + " baseObservationKeys must hold 1..16 entries");
            } else {
                List<String> manifestOrder = List.copyOf(observations.keySet());
                Set<String> seenBase = new HashSet<>();
                int previous = -1;
                for (String key : l.baseObservationKeys()) {
                    ObservationKey o = observations.get(key);
                    require(o != null, name + " base observation key is unknown: " + key);
                    require(o == null || o.base(), name + " base observation key is not a base key: " + key);
                    if (!seenBase.add(key)) {
                        violations.add(name + " duplicate base observation key " + key);
                    } else if (o != null) {
                        int position = manifestOrder.indexOf(key);
                        require(position > previous, name + " baseObservationKeys must follow the order of observations: " + key);
                        previous = position;
                    }
                }
            }
            architectures(name, l);
            if (l.editableWeightSelectors() == null) {
                violations.add(name + " editableWeightSelectors is required");
            } else {
                for (String selector : l.editableWeightSelectors()) {
                    require(selector != null && SELECTOR.matcher(selector).matches(), name + " has a malformed weight selector: " + selector);
                }
            }
            if (l.availableUpgradeKeys() == null) {
                violations.add(name + " availableUpgradeKeys is required");
            } else {
                for (String key : l.availableUpgradeKeys()) {
                    UpgradeDefinition u = upgrades.get(key);
                    require(u != null, name + " lists an unknown upgrade " + key);
                    require(u == null || (u.stages() != null && u.stages().contains(l.stageNo())),
                            name + " lists upgrade " + key + " that is not sold at this stage");
                }
            }
            if (l.allowedStrategies() == null || l.allowedStrategies().isEmpty()) {
                violations.add(name + " allowedStrategies must not be empty");
            } else {
                for (TrainingStrategy s : l.allowedStrategies()) {
                    require(s != null && profiled.contains(s), name + " allows a strategy without a profile: " + s);
                }
            }
        }
    }

    private void architectures(String name, LevelDefinition l) {
        List<List<Integer>> allowed = l.allowedArchitectures();
        if (allowed == null || allowed.isEmpty() || allowed.size() > 8) {
            violations.add(name + " allowedArchitectures must hold 1..8 entries");
        } else {
            for (List<Integer> sizes : allowed) {
                checkSizes(name + " architecture", sizes);
            }
        }
        checkSizes(name + " defaultArchitecture", l.defaultArchitecture());
        require(allowed != null && l.defaultArchitecture() != null && allowed.contains(l.defaultArchitecture()),
                name + " defaultArchitecture must be one of allowedArchitectures");
    }

    private void checkSizes(String name, List<Integer> sizes) {
        if (sizes == null || sizes.size() > 4) {
            violations.add(name + " must hold at most 4 layer sizes");
            return;
        }
        for (Integer size : sizes) {
            require(size != null && size >= 1 && size <= 16, name + " layer sizes must be in 1..16");
        }
    }

    private void rewards(WorldManifest m) {
        if (m.rewardPolicy() == null || m.rewardPolicy().outcomes() == null) {
            violations.add("rewardPolicy.outcomes is required");
            return;
        }
        Set<String> seen = new HashSet<>();
        for (OutcomeRule rule : m.rewardPolicy().outcomes()) {
            if (rule == null || rule.key() == null || rule.key().isBlank()) {
                violations.add("reward outcome key is required");
                continue;
            }
            require(seen.add(rule.key()), "duplicate reward outcome " + rule.key());
            require(rule.category() != null, "reward outcome " + rule.key() + " has no category");
            finite("reward outcome " + rule.key(), rule.reward());
        }
    }

    private void scoring(ScoringPolicy p) {
        if (p == null) {
            violations.add("scoringPolicy is required");
            return;
        }
        double[] penalties = {p.collisionPenalty(), p.dangerPenalty(), p.otherPenalty()};
        for (double penalty : penalties) {
            finite("scoring penalty", penalty);
            require(penalty >= 0 && penalty <= 100, "scoring penalties must be in 0..100");
        }
        finite("scoring qualityWeight", p.qualityWeight());
        finite("scoring speedWeight", p.speedWeight());
        require(p.qualityWeight() >= 0 && p.qualityWeight() <= 1 && p.speedWeight() >= 0 && p.speedWeight() <= 1,
                "scoring weights must be in 0..1");
        require(Math.abs(p.qualityWeight() + p.speedWeight() - 1.0) <= SUM_TOLERANCE, "scoring weights must sum to 1");
    }

    private void economy(EconomyPolicy e) {
        if (e == null) {
            violations.add("economy is required");
            return;
        }
        require(e.startBudget() >= 0 && e.attemptParticipationGrant() >= 0 && e.firstSuccessGrant() >= 0
                && e.personalBestGrant() >= 0 && e.bonusGrant() >= 0, "economy values must be >= 0");
    }

    private void defaults(TrainingDefaults d) {
        if (d == null) {
            violations.add("trainingDefaults is required");
            return;
        }
        require(d.algorithmKey() != null && !d.algorithmKey().isBlank(), "trainingDefaults.algorithmKey is required");
        double[] doubles = {d.learningRate(), d.gamma(), d.huberDelta(), d.parameterClip(), d.initWeightRange()};
        for (double value : doubles) {
            finite("trainingDefaults value", value);
        }
        require(d.learningRate() > 0, "trainingDefaults.learningRate must be > 0");
        require(d.gamma() >= 0 && d.gamma() <= 1, "trainingDefaults.gamma must be in 0..1");
        require(d.replayCapacity() >= 1, "trainingDefaults.replayCapacity must be >= 1");
        require(d.batchSize() >= 1 && d.batchSize() <= d.replayCapacity(), "trainingDefaults.batchSize must be in 1..replayCapacity");
        require(d.targetSyncEvery() >= 1, "trainingDefaults.targetSyncEvery must be >= 1");
        require(d.learnStartTransitions() >= 1, "trainingDefaults.learnStartTransitions must be >= 1");
        require(d.huberDelta() > 0, "trainingDefaults.huberDelta must be > 0");
        require(d.initWeightRange() > 0 && d.initWeightRange() <= d.parameterClip(),
                "trainingDefaults needs 0 < initWeightRange <= parameterClip");
        require(d.randomStartEvery() >= 0, "trainingDefaults.randomStartEvery must be >= 0 (0: never)");
    }

    private void text(String field, String value, int maxLength) {
        if (value == null || value.isBlank()) {
            violations.add(field + " is required");
        } else if (value.length() > maxLength) {
            violations.add(field + " is longer than " + maxLength);
        }
    }

    private void finite(String field, double value) {
        if (!Double.isFinite(value)) {
            violations.add(field + " must be a finite number");
        }
    }

    private void require(boolean condition, String message) {
        if (!condition) {
            violations.add(message);
        }
    }
}
