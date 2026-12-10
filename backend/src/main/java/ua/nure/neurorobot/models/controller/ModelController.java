package ua.nure.neurorobot.models.controller;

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
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ua.nure.neurorobot.auth.service.ParticipantPrincipal;
import ua.nure.neurorobot.infra.error.ProblemDetail;
import ua.nure.neurorobot.infra.web.ApiPaths;
import ua.nure.neurorobot.models.dto.ArchitectureRequest;
import ua.nure.neurorobot.models.dto.DecisionTraceResponse;
import ua.nure.neurorobot.models.dto.ModelCommandResponse;
import ua.nure.neurorobot.models.dto.ModelDiffResponse;
import ua.nure.neurorobot.models.dto.ModelDto;
import ua.nure.neurorobot.models.dto.ModelHistoryResponse;
import ua.nure.neurorobot.models.dto.RollbackRequest;
import ua.nure.neurorobot.models.dto.WeightsPatchRequest;
import ua.nure.neurorobot.models.service.ModelService;
import ua.nure.neurorobot.participants.service.CommandOutcome;

/**
 * A participant's own model: architecture, weights, versions, diff and decision trace. HTTP only: binds and validates the request, reads the principal, calls one
 * service method and returns its DTO (architecture section b.1).
 */
@RestController
@RequestMapping(ApiPaths.V1)
@Tag(name = "Models", description = "Module `models`. Architecture, weights, versions, diff, decision trace.")
public class ModelController {

    private static final String IDEMPOTENT_REPLAY = "Idempotent-Replay";

    private final ModelService modelService;

    /**
     * @param modelService service of this module the routes delegate to
     */
    public ModelController(ModelService modelService) {
        this.modelService = modelService;
    }

    /**
     * The participant's current model, or one of the participant's own versions.
     * Operation {@code getCurrentModel}: {@code GET /player/model}.
     */
    @Operation(operationId = "getCurrentModel", summary = "The participant's current model, or one of the participant's own versions.", security = {@SecurityRequirement(name = "participantCookie")})
    @ApiResponse(responseCode = "200", description = "Model with architecture and parameters.")
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "`SESSION_NOT_FOUND`, `PARTICIPANT_NOT_FOUND`, `MODEL_NOT_FOUND`, `ATTEMPT_NOT_FOUND`, `TRAINING_JOB_NOT_FOUND` or `WORLD_NOT_FOUND`. A resource of another participant is reported as not found.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/player/model")
    public ResponseEntity<ModelDto> getCurrentModel(
            @Parameter(hidden = true) @AuthenticationPrincipal ParticipantPrincipal participant,
            @Parameter(description = "A model version of the same participant. Default - the current model.") @RequestParam(name = "modelId", required = false) UUID modelId) {
        return ResponseEntity.status(200).body(modelService.getCurrentModel(participant.participantId(), modelId));
    }

    /**
     * Version history of the participant's model (newest first), for comparison and rollback.
     * Operation {@code listModelVersions}: {@code GET /player/model/versions}.
     */
    @Operation(operationId = "listModelVersions", summary = "Version history of the participant's model (newest first), for comparison and rollback.", security = {@SecurityRequirement(name = "participantCookie")})
    @ApiResponse(responseCode = "200", description = "Versions without parameters.")
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/player/model/versions")
    public ResponseEntity<ModelHistoryResponse> listModelVersions(
            @Parameter(hidden = true) @AuthenticationPrincipal ParticipantPrincipal participant) {
        return ResponseEntity.status(200).body(modelService.listModelVersions(participant.participantId()));
    }

    /**
     * Replaces the hidden layers. Creates a new model version with freshly initialised weights.
     * Operation {@code changeArchitecture}: {@code PUT /player/model/architecture}.
     */
    @Operation(operationId = "changeArchitecture", summary = "Replaces the hidden layers. Creates a new model version with freshly initialised weights.", description = "Inputs and outputs are fixed by the world. Initial weights come from a seed derived from the participant and the new revision, so the result is reproducible.", security = {@SecurityRequirement(name = "participantCookie")}, parameters = {@Parameter(name = "X-XSRF-TOKEN", in = ParameterIn.HEADER, required = true, description = "Value of the cookie `XSRF-TOKEN` (double-submit CSRF token).", schema = @Schema(type = "string", minLength = 16, maxLength = 128))})
    @ApiResponse(responseCode = "200", description = "New model version created and made current (or the stored response replayed).", headers = {@Header(name = "Idempotent-Replay", description = "Present with value `true` when a stored response is returned again.", schema = @Schema(type = "boolean"))})
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "`STATE_VERSION_CONFLICT` (with `currentStateVersion`), `COMMAND_ID_REUSED`, or a guard of the session state machine - `SESSION_NOT_ACTIVE`, `SESSION_PAUSED`, `SESSION_FINISHED`, `STAGE_NOT_OPEN`, `ATTEMPT_RUNNING`, `TRAINING_ACTIVE`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "422", description = "`ARCHITECTURE_NOT_ALLOWED` (not in the level's list) or `MODEL_VERSION_LIMIT`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PutMapping("/player/model/architecture")
    public ResponseEntity<ModelCommandResponse> changeArchitecture(
            @Parameter(hidden = true) @AuthenticationPrincipal ParticipantPrincipal participant,
            @Valid @RequestBody ArchitectureRequest request) {
        return respond(modelService.changeArchitecture(participant.participantId(), request));
    }

    /**
     * Sets individual weights and biases by hand. Creates a new model version (MANUAL_WEIGHTS).
     * Operation {@code patchWeights}: {@code PATCH /player/model/weights}.
     */
    @Operation(operationId = "patchWeights", summary = "Sets individual weights and biases by hand. Creates a new model version (MANUAL_WEIGHTS).", security = {@SecurityRequirement(name = "participantCookie")}, parameters = {@Parameter(name = "X-XSRF-TOKEN", in = ParameterIn.HEADER, required = true, description = "Value of the cookie `XSRF-TOKEN` (double-submit CSRF token).", schema = @Schema(type = "string", minLength = 16, maxLength = 128))})
    @ApiResponse(responseCode = "200", description = "New model version created and made current (or the stored response replayed).", headers = {@Header(name = "Idempotent-Replay", description = "Present with value `true` when a stored response is returned again.", schema = @Schema(type = "boolean"))})
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "`STATE_VERSION_CONFLICT` (with `currentStateVersion`), `COMMAND_ID_REUSED`, or a guard of the session state machine - `SESSION_NOT_ACTIVE`, `SESSION_PAUSED`, `SESSION_FINISHED`, `STAGE_NOT_OPEN`, `ATTEMPT_RUNNING`, `TRAINING_ACTIVE`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "422", description = "`WEIGHT_NOT_EDITABLE` (stage or selector), `WEIGHT_INDEX_OUT_OF_RANGE` or `MODEL_VERSION_LIMIT`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PatchMapping("/player/model/weights")
    public ResponseEntity<ModelCommandResponse> patchWeights(
            @Parameter(hidden = true) @AuthenticationPrincipal ParticipantPrincipal participant,
            @Valid @RequestBody WeightsPatchRequest request) {
        return respond(modelService.patchWeights(participant.participantId(), request));
    }

    /**
     * Makes an earlier own version current again, as a new version (ROLLBACK). Free of charge.
     * Operation {@code rollbackModel}: {@code POST /player/model/rollback}.
     */
    @Operation(operationId = "rollbackModel", summary = "Makes an earlier own version current again, as a new version (ROLLBACK). Free of charge.", security = {@SecurityRequirement(name = "participantCookie")}, parameters = {@Parameter(name = "X-XSRF-TOKEN", in = ParameterIn.HEADER, required = true, description = "Value of the cookie `XSRF-TOKEN` (double-submit CSRF token).", schema = @Schema(type = "string", minLength = 16, maxLength = 128))})
    @ApiResponse(responseCode = "200", description = "New model version created and made current (or the stored response replayed).", headers = {@Header(name = "Idempotent-Replay", description = "Present with value `true` when a stored response is returned again.", schema = @Schema(type = "boolean"))})
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "`MODEL_NOT_FOUND` (unknown id or a model of another participant).", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "`STATE_VERSION_CONFLICT` (with `currentStateVersion`), `COMMAND_ID_REUSED`, or a guard of the session state machine - `SESSION_NOT_ACTIVE`, `SESSION_PAUSED`, `SESSION_FINISHED`, `STAGE_NOT_OPEN`, `ATTEMPT_RUNNING`, `TRAINING_ACTIVE`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "422", description = "`ROLLBACK_TARGET_INVALID` (the target is the current model, or its architecture is not allowed at this stage) or `MODEL_VERSION_LIMIT`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/player/model/rollback")
    public ResponseEntity<ModelCommandResponse> rollbackModel(
            @Parameter(hidden = true) @AuthenticationPrincipal ParticipantPrincipal participant,
            @Valid @RequestBody RollbackRequest request) {
        return respond(modelService.rollbackModel(participant.participantId(), request));
    }

    /**
     * Before and after of every weight and bias between two own versions.
     * Operation {@code getModelDiff}: {@code GET /player/model/diff}.
     */
    @Operation(operationId = "getModelDiff", summary = "Before and after of every weight and bias between two own versions.", description = "Defaults - `to` is the current model, `from` is its parent.", security = {@SecurityRequirement(name = "participantCookie")})
    @ApiResponse(responseCode = "200", description = "Difference; `comparable` is false when the two architectures differ.")
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "`SESSION_NOT_FOUND`, `PARTICIPANT_NOT_FOUND`, `MODEL_NOT_FOUND`, `ATTEMPT_NOT_FOUND`, `TRAINING_JOB_NOT_FOUND` or `WORLD_NOT_FOUND`. A resource of another participant is reported as not found.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/player/model/diff")
    public ResponseEntity<ModelDiffResponse> getModelDiff(
            @Parameter(hidden = true) @AuthenticationPrincipal ParticipantPrincipal participant,
            @Parameter(description = "Older model version. Default - the parent of `to`.") @RequestParam(name = "from", required = false) UUID from,
            @Parameter(description = "Newer model version. Default - the current model.") @RequestParam(name = "to", required = false) UUID to) {
        return ResponseEntity.status(200).body(modelService.getModelDiff(participant.participantId(), from, to));
    }

    /**
     * Show the math. The real forward pass of a model for one observation.
     * Operation {@code getDecisionTrace}: {@code GET /player/model/trace}.
     */
    @Operation(operationId = "getDecisionTrace", summary = "Show the math. The real forward pass of a model for one observation.", description = "Two modes, exactly one must be used: - `observation` (and optionally `modelId`): a static situation chosen in the lab; - `attemptId` and `stepNo`: a recorded step, computed with the model frozen for that attempt. The numbers come from the same inference code the simulation uses.", security = {@SecurityRequirement(name = "participantCookie")})
    @ApiResponse(responseCode = "200", description = "Activations, weighted sums, contributions and action scores.")
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "`SESSION_NOT_FOUND`, `PARTICIPANT_NOT_FOUND`, `MODEL_NOT_FOUND`, `ATTEMPT_NOT_FOUND`, `TRAINING_JOB_NOT_FOUND` or `WORLD_NOT_FOUND`. A resource of another participant is reported as not found.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "422", description = "`OBSERVATION_SIZE_MISMATCH` or `OBSERVATION_OUT_OF_RANGE`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/player/model/trace")
    public ResponseEntity<DecisionTraceResponse> getDecisionTrace(
            @Parameter(hidden = true) @AuthenticationPrincipal ParticipantPrincipal participant,
            @Parameter(description = "A model version of the same participant. Default - the current model.") @RequestParam(name = "modelId", required = false) UUID modelId,
            @Parameter(description = "Feature values in the order of the model's `observationKeys`, comma separated (for example `1,0,1,0`).") @RequestParam(name = "observation", required = false) @Size(min = 1, max = 16) List<@DecimalMin("-1") @DecimalMax("1") Double> observation,
            @Parameter(description = "Together with `stepNo` - trace a recorded step of this attempt.") @RequestParam(name = "attemptId", required = false) UUID attemptId,
            @RequestParam(name = "stepNo", required = false) @Min(1L) @Max(500L) Integer stepNo) {
        return ResponseEntity.status(200).body(modelService.getDecisionTrace(participant.participantId(), modelId, observation, attemptId, stepNo));
    }

    private static <R> ResponseEntity<R> respond(CommandOutcome<R> outcome) {
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(outcome.status());
        if (outcome.replayed()) {
            builder.header(IDEMPOTENT_REPLAY, "true");
        }
        return builder.body(outcome.body());
    }
}
