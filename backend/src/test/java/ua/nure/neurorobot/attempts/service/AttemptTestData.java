package ua.nure.neurorobot.attempts.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.test.util.ReflectionTestUtils;
import ua.nure.neurorobot.attempts.dto.AttemptDto;
import ua.nure.neurorobot.attempts.dto.AttemptEndReason;
import ua.nure.neurorobot.attempts.dto.AttemptStatus;
import ua.nure.neurorobot.attempts.model.Attempt;
import ua.nure.neurorobot.worlds.sdk.EnvironmentState;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;

/** Small builders shared by the unit tests of the attempts module. */
final class AttemptTestData {

    static final String WORLD_KEY = "robotics";
    static final String WORLD_VERSION = "1.0.0";
    static final Instant NOW = Instant.parse("2026-12-14T10:00:00Z");

    private AttemptTestData() {
    }

    /** Level 1 of robotics: 3 attempts, 30 ticks, 400 ms. */
    static LevelDefinition level(int stage) {
        return new LevelDefinition(stage, "Level " + stage, 3, stage == 1 ? 30 : 50, stage == 1 ? 400 : 350,
                List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right"), List.of(), List.of(), List.of(), List.of(),
                List.of(), stage == 1 ? 1001L : 2002L);
    }

    static EnvironmentState state(int tick, boolean ended) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("x", tick);
        return new EnvironmentState(tick, ended, data);
    }

    /** A RUNNING attempt with an id (the entity has no id setter: the database generates it). */
    static Attempt attempt(UUID id, UUID participantId, int stage, int attemptNo) {
        Attempt a = new Attempt();
        ReflectionTestUtils.setField(a, "id", id);
        a.setParticipantId(participantId);
        a.setStageNo(stage);
        a.setAttemptNo(attemptNo);
        a.setModelId(UUID.randomUUID());
        a.setWorldKey(WORLD_KEY);
        a.setWorldVersion(WORLD_VERSION);
        a.setEnvironmentSeed(stage == 1 ? 1001L : 2002L);
        a.setEnvironmentDigest("a".repeat(64));
        a.setCommandId(UUID.randomUUID());
        a.setStartedAt(NOW);
        a.setCurrentState(state(0, false));
        return a;
    }

    static AttemptDto dto(UUID id, int stage, int attemptNo, AttemptStatus status, boolean best) {
        boolean success = status == AttemptStatus.SUCCESS;
        return new AttemptDto(id, stage, attemptNo, UUID.randomUUID(), 2, status,
                status == AttemptStatus.RUNNING ? null : success ? AttemptEndReason.GOAL : AttemptEndReason.LOOP, NOW,
                status == AttemptStatus.RUNNING ? null : NOW, 0, null, 0, 0, 0, 0, 0,
                success ? new BigDecimal("100.000") : null, success ? new BigDecimal("100.000") : null,
                success ? new BigDecimal("100.000") : null, 0.0, 0, best);
    }
}
