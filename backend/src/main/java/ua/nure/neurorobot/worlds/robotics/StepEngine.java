package ua.nure.neurorobot.worlds.robotics;

import java.util.ArrayList;
import java.util.List;
import ua.nure.neurorobot.worlds.sdk.EnvironmentState;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.RewardPolicy;
import ua.nure.neurorobot.worlds.sdk.RunMode;
import ua.nure.neurorobot.worlds.sdk.StepResult;

/** The step rules of contract section 6, in order. */
final class StepEngine {

    private StepEngine() {}

    /**
     * Applies one action without modifying the given state.
     *
     * @throws IllegalArgumentException when the state has ended or the action is unknown
     */
    static StepResult step(
            GridMap map, LevelDefinition level, RewardPolicy rewards, EnvironmentState state, String action) {
        if (state.ended()) {
            throw new IllegalArgumentException("the run has ended");
        }
        GridState s = GridState.fromData(state.data());
        // 1. new heading
        Heading heading =
                switch (action == null ? "" : action) {
                    case "MOVE_FORWARD" -> s.heading();
                    case "MOVE_LEFT" -> s.heading().left();
                    case "MOVE_RIGHT" -> s.heading().right();
                    default -> throw new IllegalArgumentException("unknown action: " + action);
                };
        // 2. target cell
        Cell target = new Cell(s.x() + heading.dx(), s.y() + heading.dy());
        List<String> outcomes = new ArrayList<>();
        List<String> bonusIds = new ArrayList<>(s.collectedBonusIds());
        List<Integer> visited = new ArrayList<>(s.visited());
        List<Integer> seen = new ArrayList<>(s.seen());
        int collisions = s.collisions();
        int dangerous = s.dangerousDecisions();
        int other = s.otherMistakes();
        int x = s.x();
        int y = s.y();
        boolean ended = false;
        boolean success = false;
        String endReason = null;
        boolean moved = false;
        int mistake = 0;
        if (map.blocked(target)) {
            // 3. collision
            outcomes.add("COLLISION");
            collisions++;
            mistake = 1;
        } else {
            // 4. move
            moved = true;
            x = target.x();
            y = target.y();
            int index = target.index(map.width());
            boolean seenBefore = visited.contains(index);
            if (target.equals(map.goal())) {
                outcomes.add("GOAL");
                ended = true;
                success = true;
                endReason = "GOAL";
            } else if (map.hazard(target)) {
                outcomes.add("HAZARD");
                dangerous++;
                mistake = 1;
            } else if (seenBefore) {
                outcomes.add("REVISIT");
                other++;
                mistake = 1;
            }
            if (!seenBefore) {
                visited.add(index);
            }
            // 5. bonus
            int bonus = map.bonusIndex(target);
            if (bonus >= 0 && !bonusIds.contains("b" + (bonus + 1))) {
                outcomes.add("BONUS");
                bonusIds.add("b" + (bonus + 1));
            }
            // 6. progress
            if (!ended) {
                int before = Math.abs(map.goal().x() - s.x()) + Math.abs(map.goal().y() - s.y());
                int after = Math.abs(map.goal().x() - x) + Math.abs(map.goal().y() - y);
                outcomes.add(after < before ? "PROGRESS" : "REGRESS");
            }
        }
        // 7. step
        outcomes.add("STEP");
        int tick = state.tick() + 1;
        GridState next = new GridState(
                s.stage(), s.mode(), x, y, heading, bonusIds, visited, collisions, dangerous, other, seen, s.map());
        // 8. end checks
        if (!ended && s.mode() == RunMode.SCORED) {
            int code = next.code(map);
            if (seen.contains(code)) {
                ended = true;
                endReason = "LOOP";
            } else {
                seen.add(code);
            }
        }
        if (!ended && tick == level.tickLimit()) {
            ended = true;
            endReason = "TICK_LIMIT";
        }
        next = new GridState(
                s.stage(), s.mode(), x, y, heading, bonusIds, visited, collisions, dangerous, other, seen, s.map());
        EnvironmentState nextState = new EnvironmentState(tick, ended, next.toData());
        return new StepResult(
                nextState,
                List.copyOf(outcomes),
                rewards.neutralReward(outcomes),
                mistake,
                success,
                ended,
                endReason);
    }
}
