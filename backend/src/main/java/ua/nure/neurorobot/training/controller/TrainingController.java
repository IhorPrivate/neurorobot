package ua.nure.neurorobot.training.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ua.nure.neurorobot.auth.service.ParticipantPrincipal;
import ua.nure.neurorobot.infra.error.ProblemDetail;
import ua.nure.neurorobot.infra.web.ApiPaths;
import ua.nure.neurorobot.participants.service.CommandOutcome;
import ua.nure.neurorobot.training.dto.TrainRequest;
import ua.nure.neurorobot.training.dto.TrainResponse;
import ua.nure.neurorobot.training.dto.TrainingJobDto;
import ua.nure.neurorobot.training.service.TrainingService;

/**
 * Reinforcement-learning jobs of a participant. HTTP only: binds and validates the request, reads the principal, calls one
 * service method and returns its DTO (architecture section b.1).
 */
@RestController
@RequestMapping(ApiPaths.V1)
@Tag(name = "Training", description = "Module `training`. Reinforcement-learning jobs.")
public class TrainingController {

    private static final String IDEMPOTENT_REPLAY = "Idempotent-Replay";

    private final TrainingService trainingService;

    /**
     * @param trainingService service of this module the routes delegate to
     */
    public TrainingController(TrainingService trainingService) {
        this.trainingService = trainingService;
    }

    /**
     * Buys a training pack and queues the job. Progress arrives as events; the result is a new model version.
     * Operation {@code startTraining}: {@code POST /player/train}.
     */
    @Operation(operationId = "startTraining", summary = "Buys a training pack and queues the job. Progress arrives as events; the result is a new model version.", description = "The price is charged in the same transaction that creates the job. One unfinished job per participant. A job that fails is refunded automatically.", security = {@SecurityRequirement(name = "participantCookie")}, parameters = {@Parameter(name = "X-XSRF-TOKEN", in = ParameterIn.HEADER, required = true, description = "Value of the cookie `XSRF-TOKEN` (double-submit CSRF token).", schema = @Schema(type = "string", minLength = 16, maxLength = 128))})
    @ApiResponse(responseCode = "202", description = "Job queued.")
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "`STATE_VERSION_CONFLICT` (with `currentStateVersion`), `COMMAND_ID_REUSED`, or a guard of the session state machine - `SESSION_NOT_ACTIVE`, `SESSION_PAUSED`, `SESSION_FINISHED`, `STAGE_NOT_OPEN`, `ATTEMPT_RUNNING`, `TRAINING_ACTIVE`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "422", description = "`INSUFFICIENT_BALANCE`, `PACK_NOT_AVAILABLE` (unknown key or wrong stage), `PACK_LIMIT_REACHED` or `STRATEGY_NOT_ALLOWED`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/player/train")
    public ResponseEntity<TrainResponse> startTraining(
            @Parameter(hidden = true) @AuthenticationPrincipal ParticipantPrincipal participant,
            @Valid @RequestBody TrainRequest request) {
        return respond(trainingService.startTraining(participant.participantId(), request));
    }

    /**
     * Status, progress and per-episode summaries of one own training job.
     * Operation {@code getTrainingJob}: {@code GET /player/train/{jobId}}.
     */
    @Operation(operationId = "getTrainingJob", summary = "Status, progress and per-episode summaries of one own training job.", security = {@SecurityRequirement(name = "participantCookie")})
    @ApiResponse(responseCode = "200", description = "Job with `episodes`.")
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "`SESSION_NOT_FOUND`, `PARTICIPANT_NOT_FOUND`, `MODEL_NOT_FOUND`, `ATTEMPT_NOT_FOUND`, `TRAINING_JOB_NOT_FOUND` or `WORLD_NOT_FOUND`. A resource of another participant is reported as not found.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/player/train/{jobId}")
    public ResponseEntity<TrainingJobDto> getTrainingJob(
            @Parameter(hidden = true) @AuthenticationPrincipal ParticipantPrincipal participant,
            @PathVariable("jobId") UUID jobId) {
        return ResponseEntity.status(200).body(trainingService.getTrainingJob(participant.participantId(), jobId));
    }

    private static <R> ResponseEntity<R> respond(CommandOutcome<R> outcome) {
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(outcome.status());
        if (outcome.replayed()) {
            builder.header(IDEMPOTENT_REPLAY, "true");
        }
        return builder.body(outcome.body());
    }
}
