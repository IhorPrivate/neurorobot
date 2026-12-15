package ua.nure.neurorobot.training.controller;

import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import ua.nure.neurorobot.auth.config.NrAuthenticationToken;
import ua.nure.neurorobot.auth.config.SecurityConfig;
import ua.nure.neurorobot.auth.service.ParticipantPrincipal;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.infra.error.ProblemResponseWriter;
import ua.nure.neurorobot.participants.service.CommandOutcome;
import ua.nure.neurorobot.training.dto.TrainResponse;
import ua.nure.neurorobot.training.dto.TrainingEpisodeDto;
import ua.nure.neurorobot.training.dto.TrainingJobDto;
import ua.nure.neurorobot.training.dto.TrainingJobStatus;
import ua.nure.neurorobot.training.dto.TrainingSummaryDto;
import ua.nure.neurorobot.training.service.TrainingService;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;

/** The two training routes on the real security chain with the service mocked (rows S01 to S04). */
@WebMvcTest(controllers = TrainingController.class)
@Import({SecurityConfig.class, ProblemResponseWriter.class})
class TrainingControllerWebMvcTest {

    private static final Instant AT = Instant.parse("2026-12-14T10:00:00Z");

    private static final String VALID = """
            {
              "commandId": "5f0c2f0e-8a35-4c0f-9d0b-0a7a3e3f9a11",
              "expectedStateVersion": 3,
              "packKey": "train.demo",
              "strategy": "EXPLORER"
            }
            """;

    private final UUID participantId = UUID.randomUUID();
    private final UUID jobId = UUID.randomUUID();

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private TrainingService trainingService;

    private RequestPostProcessor participant() {
        return authentication(new NrAuthenticationToken(new ParticipantPrincipal(participantId, UUID.randomUUID())));
    }

    private TrainingJobDto job(List<TrainingEpisodeDto> episodes) {
        return new TrainingJobDto(jobId, 1, "train.demo", TrainingStrategy.EXPLORER, TrainingJobStatus.QUEUED, 30, 0, 0,
                UUID.randomUUID(), null, AT, null, null, null, new TrainingSummaryDto(null, null, null, null, null), episodes);
    }

    @Test
    @DisplayName("S01 a valid start answers 202 with the body; a replayed outcome adds Idempotent-Replay: true")
    void S01_start_answers202_andReplayHeader() throws Exception {
        // red when the replay header line is dropped
        TrainResponse body = new TrainResponse(4L, job(null), 100, null);
        when(trainingService.startTraining(eq(participantId), any()))
                .thenReturn(new CommandOutcome<>(202, body, false))
                .thenReturn(new CommandOutcome<>(202, body, true));

        mvc.perform(post("/api/v1/player/train").with(participant()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isAccepted())
                .andExpect(header().doesNotExist("Idempotent-Replay"))
                .andExpect(jsonPath("$.stateVersion").value(4))
                .andExpect(jsonPath("$.job.status").value("QUEUED"))
                .andExpect(jsonPath("$.job.packKey").value("train.demo"))
                .andExpect(jsonPath("$.walletBalance").value(100));
        mvc.perform(post("/api/v1/player/train").with(participant()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isAccepted())
                .andExpect(header().string("Idempotent-Replay", "true"));
    }

    @Test
    @DisplayName("S02 a missing commandId and a bad packKey answer 400 VALIDATION_FAILED with the field; an unknown strategy answers 400 MALFORMED_REQUEST")
    void S02_start_validation() throws Exception {
        // red when @Valid is removed from the request body
        String invalid = """
                {"expectedStateVersion": 3, "packKey": "BAD KEY", "strategy": "EXPLORER"}
                """;
        String unknownStrategy = """
                {"commandId": "5f0c2f0e-8a35-4c0f-9d0b-0a7a3e3f9a11", "expectedStateVersion": 3,
                 "packKey": "train.demo", "strategy": "RECKLESS"}
                """;

        mvc.perform(post("/api/v1/player/train").with(participant()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(invalid))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[*].field").value(hasItem("commandId")))
                .andExpect(jsonPath("$.errors[*].field").value(hasItem("packKey")));
        mvc.perform(post("/api/v1/player/train").with(participant()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(unknownStrategy))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    @DisplayName("S03 without a principal both routes answer 401; a start without the CSRF token answers 403 CSRF_INVALID")
    void S03_permissions() throws Exception {
        // red when /player/train is permitted without a participant or without the CSRF token
        mvc.perform(post("/api/v1/player/train").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mvc.perform(get("/api/v1/player/train/" + jobId))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mvc.perform(post("/api/v1/player/train").with(participant())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
    }

    @Test
    @DisplayName("S04 a job of the caller answers 200 with its episodes; TRAINING_JOB_NOT_FOUND from the service answers 404 problem JSON")
    void S04_getJob() throws Exception {
        // red when the controller catches the not-found and answers 200
        UUID other = UUID.randomUUID();
        when(trainingService.getTrainingJob(participantId, jobId))
                .thenReturn(job(List.of(new TrainingEpisodeDto(1, 0.5, 12, true))));
        when(trainingService.getTrainingJob(participantId, other))
                .thenThrow(new ApiException(ProblemCode.TRAINING_JOB_NOT_FOUND, "No training job of yours has this id."));

        mvc.perform(get("/api/v1/player/train/" + jobId).with(participant()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.episodes[0].episodeNo").value(1))
                .andExpect(jsonPath("$.episodes[0].success").value(true));
        mvc.perform(get("/api/v1/player/train/" + other).with(participant()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TRAINING_JOB_NOT_FOUND"));
    }
}
