package ua.nure.neurorobot.wallet;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import ua.nure.neurorobot.participants.service.PlayerContext;
import ua.nure.neurorobot.sessions.dto.StageStatus;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.service.ParticipantActivity;
import ua.nure.neurorobot.sessions.service.SessionState;
import ua.nure.neurorobot.worlds.sdk.EconomyPolicy;
import ua.nure.neurorobot.worlds.sdk.UpgradeDefinition;
import ua.nure.neurorobot.worlds.sdk.UpgradeKind;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/** The economy and the shop of the world robotics 1.0.0 (robotics-world-v1.md, sections 14 and 17), shared by the wallet tests. */
public final class RoboticsShop {

    public static final String WORLD_KEY = "robotics";
    public static final String WORLD_VERSION = "1.0.0";

    public static final EconomyPolicy ECONOMY = new EconomyPolicy(100, 20, 40, 15, 10);

    public static final UpgradeDefinition DEMO = new UpgradeDefinition("train.demo", UpgradeKind.TRAINING_PACK,
            "Demo training", "30 free training episodes.", 0, List.of(1), 30, null, 3);
    public static final UpgradeDefinition SMALL = new UpgradeDefinition("train.small", UpgradeKind.TRAINING_PACK,
            "Short training", "30 training episodes.", 30, List.of(2), 30, null, null);
    public static final UpgradeDefinition MEDIUM = new UpgradeDefinition("train.medium", UpgradeKind.TRAINING_PACK,
            "Training", "60 training episodes.", 50, List.of(2), 60, null, null);
    public static final UpgradeDefinition LARGE = new UpgradeDefinition("train.large", UpgradeKind.TRAINING_PACK,
            "Long training", "120 training episodes.", 80, List.of(2), 120, null, null);
    public static final UpgradeDefinition HAZARD = new UpgradeDefinition("sensor.hazard_ahead", UpgradeKind.SENSOR,
            "Danger sensor", "A new input: danger ahead.", 40, List.of(2), null, "hazard_ahead", 1);
    public static final UpgradeDefinition BONUS = new UpgradeDefinition("sensor.bonus_side", UpgradeKind.SENSOR,
            "Bonus sensor", "A new input: bonus beside.", 30, List.of(2), null, "bonus_side", 1);

    /** The manifest's list, in manifest order. */
    public static final List<UpgradeDefinition> UPGRADES = List.of(DEMO, SMALL, MEDIUM, LARGE, HAZARD, BONUS);

    private RoboticsShop() {
    }

    /**
     * What {@code WorldConfigService.getAllowedUpgrades} answers: the {@code availableUpgradeKeys} of the level.
     *
     * @param stage 1 or 2; any other stage throws like the real service
     * @return the items sold at the stage
     */
    public static List<UpgradeDefinition> soldAt(int stage) {
        return switch (stage) {
            case 1 -> List.of(DEMO);
            case 2 -> List.of(SMALL, MEDIUM, LARGE, HAZARD, BONUS);
            default -> throw new IllegalArgumentException("no shop at stage " + stage);
        };
    }

    /** A manifest with the given economy and the robotics upgrades; every other part is null. */
    public static WorldManifest manifest(EconomyPolicy economy) {
        return new WorldManifest(WORLD_KEY, WORLD_VERSION, null, null, null, null, null, null, null, null, null, economy,
                UPGRADES, null, null, 0.05, null, null, null);
    }

    /** A world adapter whose manifest has the given economy. */
    public static WorldAdapter adapter(EconomyPolicy economy) {
        WorldManifest manifest = manifest(economy);
        WorldAdapter adapter = mock(WorldAdapter.class);
        when(adapter.manifest()).thenReturn(manifest);
        return adapter;
    }

    /** A player context of an ACTIVE, not paused session at the given stage. */
    public static PlayerContext context(UUID participantId, UUID sessionId, int stage, int balance) {
        return new PlayerContext(participantId, sessionId, new SessionState(SessionStatus.ACTIVE, stage, false, 5),
                new ParticipantActivity(stage, StageStatus.OPEN, 0, 3, false, false, true, true), WORLD_KEY, WORLD_VERSION,
                UUID.randomUUID(), balance, 7L, 8L);
    }
}
