package ua.nure.neurorobot.participants;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.models.dto.ModelDto;
import ua.nure.neurorobot.models.dto.ModelOrigin;
import ua.nure.neurorobot.scores.dto.PlayerScoresDto;
import ua.nure.neurorobot.worlds.dto.WorldLevelSummaryDto;
import ua.nure.neurorobot.worlds.dto.WorldSummaryDto;
import ua.nure.neurorobot.worlds.dto.WorldViewDto;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.WorldType;

/** Answers of the mocked ports of the participants integration tests: small but complete records. */
public final class ParticipantsItData {

    /** The installed world the start-budget listener reads its economy from. */
    public static final String WORLD_KEY = "robotics";

    /** Version of that world. */
    public static final String WORLD_VERSION = "1.1.0";

    /** Title of the world in the lookup answer. */
    public static final String WORLD_TITLE = "Robotics";

    private ParticipantsItData() {
    }

    /** The base inputs of robotics level 1 (RoboticsManifest), which the INITIAL model of a join is built from. */
    private static final List<String> BASE_KEYS = List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right");

    /** A level with the given attempt limit, the real base inputs, one hidden layer and one editable weight selector. */
    public static LevelDefinition level(int maxAttempts) {
        return new LevelDefinition(1, "Level", maxAttempts, 100, 100, BASE_KEYS, List.of(), List.of(4), List.of("w1"), List.of(),
                List.of(), 0L);
    }

    /** The world summary of the lookup. */
    public static WorldSummaryDto worldSummary() {
        return new WorldSummaryDto(WORLD_KEY, WORLD_VERSION, WORLD_TITLE, "A robot finds its way.", WorldType.GRID_NAVIGATION,
                List.of(new WorldLevelSummaryDto(1, "Architect"), new WorldLevelSummaryDto(2, "Trainer")));
    }

    /** The world view of the snapshot. */
    public static WorldViewDto worldView() {
        return new WorldViewDto(WORLD_KEY, WORLD_VERSION, WORLD_TITLE, "A robot finds its way.", WorldType.GRID_NAVIGATION,
                List.of(), List.of(), List.of(), null, List.of(), 0.1, null);
    }

    /** The current model of the snapshot. */
    public static ModelDto model() {
        return new ModelDto(UUID.randomUUID(), 1, null, null, 1, ModelOrigin.INITIAL, (ModelArchitecture) null,
                (ModelParameters) null, "0".repeat(64), Instant.now());
    }

    /** The scores of a participant without attempts. */
    public static PlayerScoresDto scores() {
        return new PlayerScoresDto(List.of(), BigDecimal.ZERO, null);
    }
}
