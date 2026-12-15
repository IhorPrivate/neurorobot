package ua.nure.neurorobot.worlds.robotics;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.worlds.sdk.EnvironmentState;
import ua.nure.neurorobot.worlds.sdk.RunMode;
import ua.nure.neurorobot.worlds.sdk.StepResult;

/** A state stored as jsonb in {@code attempts.current_state} and read back must step like the original. */
class StateRoundTripTest {

    private static final String PATH = "FFLRFLFFFFRFF";

    private final JsonMapper mapper = JsonMapper.builder().build();
    private final RoboticsWorld world = new RoboticsWorld();

    private Map<String, Object> viaJson(Map<String, Object> data) {
        String json = mapper.writeValueAsString(data);
        return mapper.readValue(json, new TypeReference<Map<String, Object>>() {});
    }

    private static Object widened(Object value) {
        if (value instanceof Integer i) {
            return i.longValue();
        }
        if (value instanceof List<?> list) {
            List<Object> out = new ArrayList<>();
            list.forEach(e -> out.add(widened(e)));
            return out;
        }
        return value;
    }

    private static Map<String, Object> allLong(Map<String, Object> data) {
        Map<String, Object> out = new LinkedHashMap<>();
        data.forEach((k, v) -> out.put(k, widened(v)));
        return out;
    }

    @Test
    @DisplayName("T28 after every step of FFLRFLFFFFRFF a state read back from JSON (Integer or Long numbers) steps like the original")
    void state_survivesJsonRoundTrip() {
        EnvironmentState state = world.initialState(2002L, 2, RunMode.SCORED);

        for (char letter : PATH.toCharArray()) {
            EnvironmentState viaIntegers = new EnvironmentState(state.tick(), state.ended(), viaJson(state.data()));
            EnvironmentState viaLongs = new EnvironmentState(state.tick(), state.ended(), allLong(viaJson(state.data())));
            String action = Play.action(letter);

            StepResult original = world.step(state, action);

            assertThat(world.step(viaIntegers, action)).isEqualTo(original);
            assertThat(world.step(viaLongs, action)).isEqualTo(original);
            assertThat(world.observe(viaLongs).featureValues()).containsExactly(world.observe(state).featureValues());
            state = original.nextState();
        }
        assertThat(state.ended()).isTrue();
        // red when fromData casts a number with (Integer): the Long variant would throw
    }
}
