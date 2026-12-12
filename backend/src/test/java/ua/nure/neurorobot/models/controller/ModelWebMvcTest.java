package ua.nure.neurorobot.models.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import ua.nure.neurorobot.ai.DenseModelFactory;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.auth.config.NrAuthenticationToken;
import ua.nure.neurorobot.auth.config.SecurityConfig;
import ua.nure.neurorobot.auth.service.AdminPrincipal;
import ua.nure.neurorobot.auth.service.ParticipantPrincipal;
import ua.nure.neurorobot.infra.error.ProblemResponseWriter;
import ua.nure.neurorobot.models.dto.ModelCommandResponse;
import ua.nure.neurorobot.models.dto.ModelDto;
import ua.nure.neurorobot.models.dto.ModelOrigin;
import ua.nure.neurorobot.models.service.ModelService;
import ua.nure.neurorobot.participants.service.CommandOutcome;

/** The model routes on the real security chain with the service mocked: query binding, replay header, CSRF and roles. */
@WebMvcTest(controllers = {ModelController.class, ModelInspectorController.class})
@Import({SecurityConfig.class, ProblemResponseWriter.class})
class ModelWebMvcTest {

    private static final UUID PARTICIPANT = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID SESSION = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID ADMIN = UUID.fromString("00000000-0000-0000-0000-0000000000ad");
    private static final UUID MODEL = UUID.fromString("00000000-0000-0000-0000-0000000000c1");

    private static final String PATCH_BODY = """
            {
              "commandId": "5f0c2f0e-8a35-4c0f-9d0b-0a7a3e3f9a11",
              "expectedStateVersion": 7,
              "changes": [{"layer": 0, "to": 1, "from": 3, "value": 0.25}]
            }
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ModelService modelService;

    private static RequestPostProcessor participant() {
        return authentication(new NrAuthenticationToken(new ParticipantPrincipal(PARTICIPANT, SESSION)));
    }

    private static RequestPostProcessor admin() {
        return authentication(new NrAuthenticationToken(new AdminPrincipal(ADMIN, "teacher")));
    }

    private static ModelCommandResponse response() {
        ModelArchitecture architecture = new DenseModelFactory().architecture(List.of("a", "b"), List.of("x", "y"), List.of());
        ModelParameters parameters = new DenseModelFactory().initialise(architecture, 1L, 0.5);
        ModelDto model = new ModelDto(MODEL, 4, UUID.randomUUID(), null, 2, ModelOrigin.MANUAL_WEIGHTS, architecture,
                parameters, "a".repeat(64), Instant.parse("2026-12-10T10:00:00Z"));
        return new ModelCommandResponse(8L, model);
    }

    @Test
    @DisplayName("T45 GET /player/model/trace binds observation=1,0,1,0 to [1.0, 0.0, 1.0, 0.0]; 17 values or 1.5 answer 400 VALIDATION_FAILED")
    @SuppressWarnings("unchecked")
    void trace_observationQuery_isBoundAndValidated() throws Exception {
        mvc.perform(get("/api/v1/player/model/trace").param("observation", "1,0,1,0").with(participant()))
                .andExpect(status().isOk());

        ArgumentCaptor<List<Double>> observation = ArgumentCaptor.forClass((Class<List<Double>>) (Class<?>) List.class);
        verify(modelService).getDecisionTrace(eq(PARTICIPANT), isNull(), observation.capture(), isNull(), isNull());
        assertThat(observation.getValue()).containsExactly(1.0, 0.0, 1.0, 0.0);

        mvc.perform(get("/api/v1/player/model/trace").param("observation", "0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0")
                        .with(participant()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mvc.perform(get("/api/v1/player/model/trace").param("observation", "1.5,0,0,0").with(participant()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        // red when @Size is removed from the observation parameter: 17 values then answer 200
    }

    @Test
    @DisplayName("T46 PATCH /player/model/weights sets Idempotent-Replay: true for a replayed outcome; without a CSRF token it answers 403 CSRF_INVALID")
    void patchWeights_replayAndCsrf_areAnsweredByTheController() throws Exception {
        when(modelService.patchWeights(eq(PARTICIPANT), any())).thenReturn(new CommandOutcome<>(200, response(), true));

        mvc.perform(patch("/api/v1/player/model/weights").with(participant()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(PATCH_BODY))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replay", "true"))
                .andExpect(jsonPath("$.stateVersion").value(8));

        when(modelService.patchWeights(eq(PARTICIPANT), any())).thenReturn(new CommandOutcome<>(200, response(), false));
        mvc.perform(patch("/api/v1/player/model/weights").with(participant()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(PATCH_BODY))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Idempotent-Replay"));

        mvc.perform(patch("/api/v1/player/model/weights").with(participant())
                        .contentType(MediaType.APPLICATION_JSON).content(PATCH_BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        // red when the header is written under another name
    }

    @Test
    @DisplayName("T47 the inspector route passes the admin, session, participant and model ids; a participant principal gets 401 or 403 and the service is not called")
    void inspectModel_roles_areEnforced() throws Exception {
        String url = "/api/v1/admin/sessions/{sessionId}/participants/{participantId}/model";

        int denied = mvc.perform(get(url, SESSION, PARTICIPANT).with(participant()))
                .andReturn().getResponse().getStatus();
        assertThat(denied).isIn(401, 403);
        verifyNoInteractions(modelService);

        mvc.perform(get(url, SESSION, PARTICIPANT).param("modelId", MODEL.toString()).with(admin()))
                .andExpect(status().isOk());
        verify(modelService).inspectModel(ADMIN, SESSION, PARTICIPANT, MODEL);
        // red when /admin/** is permitted for everyone: the participant principal then reaches the service
    }
}
