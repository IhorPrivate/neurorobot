package ua.nure.neurorobot.models;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.ai.ModelFactory;
import ua.nure.neurorobot.ai.ModelInference;
import ua.nure.neurorobot.ai.ModelValidator;
import ua.nure.neurorobot.models.dto.ModelOrigin;
import ua.nure.neurorobot.models.dto.ModelUpdatedData;
import ua.nure.neurorobot.models.service.AttemptStepSource;
import ua.nure.neurorobot.models.service.ModelCommands;
import ua.nure.neurorobot.models.service.ModelQuery;
import ua.nure.neurorobot.models.service.ModelService;
import ua.nure.neurorobot.support.AbstractIT;

class ModelsContextIT extends AbstractIT {

    @Autowired
    private ApplicationContext context;

    @Autowired
    private JsonMapper jsonMapper;

    @Test
    @DisplayName("T54 the application has exactly one bean of each model port and ai type and no StubModel bean")
    void context_hasOneBeanPerPortAndNoModelStubs() {
        for (Class<?> type : List.of(ModelFactory.class, ModelValidator.class, ModelInference.class, ModelService.class,
                ModelQuery.class, ModelCommands.class, AttemptStepSource.class)) {
            assertThat(context.getBeansOfType(type)).as("beans of %s", type.getSimpleName()).hasSize(1);
        }
        for (String name : context.getBeanDefinitionNames()) {
            Class<?> type = context.getType(name, false);
            if (type != null) {
                assertThat(type.getSimpleName()).as("bean %s", name).doesNotStartWith("StubModel");
            }
        }
        // red when a second ModelInference bean is registered: two beans of that type
    }

    @Test
    @DisplayName("T55 ModelUpdatedData written by the application JsonMapper has exactly the 9 keys of events.md and no parameters")
    @SuppressWarnings("unchecked")
    void modelUpdatedData_asJson_hasTheContractKeysOnly() {
        ModelUpdatedData data = new ModelUpdatedData(UUID.randomUUID(), 8L, UUID.randomUUID(), 4, UUID.randomUUID(),
                ModelOrigin.MANUAL_WEIGHTS, 2, List.of(2), List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right"));

        Map<String, Object> json = jsonMapper.readValue(jsonMapper.writeValueAsString(data), Map.class);

        assertThat(json.keySet()).containsExactlyInAnyOrder("participantId", "stateVersion", "modelId", "revision",
                "parentModelId", "origin", "stageNo", "hiddenLayerSizes", "observationKeys");
        assertThat(json.keySet()).doesNotContain("parameters", "weights", "biases");
        assertThat(json.get("origin")).isEqualTo("MANUAL_WEIGHTS");
        assertThat(json.get("stateVersion")).isEqualTo(8);
        // red when a parameters field is added to the record
    }
}
