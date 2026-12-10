package ua.nure.neurorobot.models.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ua.nure.neurorobot.auth.service.AdminPrincipal;
import ua.nure.neurorobot.infra.error.ProblemDetail;
import ua.nure.neurorobot.infra.web.ApiPaths;
import ua.nure.neurorobot.models.dto.DecisionTraceResponse;
import ua.nure.neurorobot.models.dto.ModelDiffResponse;
import ua.nure.neurorobot.models.dto.ModelDto;
import ua.nure.neurorobot.models.dto.ModelHistoryResponse;
import ua.nure.neurorobot.models.service.ModelService;

/**
 * Read-only inspector of a participant's model for the teacher. HTTP only: binds and validates the request, reads the principal, calls one
 * service method and returns its DTO (architecture section b.1).
 */
@RestController
@RequestMapping(ApiPaths.V1)
@Tag(name = "Models", description = "Module `models`. Architecture, weights, versions, diff, decision trace.")
public class ModelInspectorController {

    private final ModelService modelService;

    /**
     * @param modelService service of this module the routes delegate to
     */
    public ModelInspectorController(ModelService modelService) {
        this.modelService = modelService;
    }

    /**
     * Inspector. A participant's current model, or one of its versions.
     * Operation {@code inspectModel}: {@code GET /admin/sessions/{sessionId}/participants/{participantId}/model}.
     */
    @Operation(operationId = "inspectModel", summary = "Inspector. A participant's current model, or one of its versions.", security = {@SecurityRequirement(name = "adminCookie")})
    @ApiResponse(responseCode = "200", description = "Model with architecture and parameters.")
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "`SESSION_NOT_FOUND`, `PARTICIPANT_NOT_FOUND`, `MODEL_NOT_FOUND`, `ATTEMPT_NOT_FOUND`, `TRAINING_JOB_NOT_FOUND` or `WORLD_NOT_FOUND`. A resource of another participant is reported as not found.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/admin/sessions/{sessionId}/participants/{participantId}/model")
    public ResponseEntity<ModelDto> inspectModel(
            @Parameter(hidden = true) @AuthenticationPrincipal AdminPrincipal admin,
            @PathVariable("sessionId") UUID sessionId,
            @PathVariable("participantId") UUID participantId,
            @Parameter(description = "A model version of the same participant. Default - the current model.") @RequestParam(name = "modelId", required = false) UUID modelId) {
        return ResponseEntity.status(200).body(modelService.inspectModel(admin.adminId(), sessionId, participantId, modelId));
    }

    /**
     * Inspector. Version history of a participant's model.
     * Operation {@code inspectModelVersions}: {@code GET /admin/sessions/{sessionId}/participants/{participantId}/model/versions}.
     */
    @Operation(operationId = "inspectModelVersions", summary = "Inspector. Version history of a participant's model.", security = {@SecurityRequirement(name = "adminCookie")})
    @ApiResponse(responseCode = "200", description = "Versions without parameters.")
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "`SESSION_NOT_FOUND`, `PARTICIPANT_NOT_FOUND`, `MODEL_NOT_FOUND`, `ATTEMPT_NOT_FOUND`, `TRAINING_JOB_NOT_FOUND` or `WORLD_NOT_FOUND`. A resource of another participant is reported as not found.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/admin/sessions/{sessionId}/participants/{participantId}/model/versions")
    public ResponseEntity<ModelHistoryResponse> inspectModelVersions(
            @Parameter(hidden = true) @AuthenticationPrincipal AdminPrincipal admin,
            @PathVariable("sessionId") UUID sessionId,
            @PathVariable("participantId") UUID participantId) {
        return ResponseEntity.status(200).body(modelService.inspectModelVersions(admin.adminId(), sessionId, participantId));
    }

    /**
     * Inspector. Before and after between two versions of a participant's model.
     * Operation {@code inspectModelDiff}: {@code GET /admin/sessions/{sessionId}/participants/{participantId}/model/diff}.
     */
    @Operation(operationId = "inspectModelDiff", summary = "Inspector. Before and after between two versions of a participant's model.", security = {@SecurityRequirement(name = "adminCookie")})
    @ApiResponse(responseCode = "200", description = "Difference.")
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "`SESSION_NOT_FOUND`, `PARTICIPANT_NOT_FOUND`, `MODEL_NOT_FOUND`, `ATTEMPT_NOT_FOUND`, `TRAINING_JOB_NOT_FOUND` or `WORLD_NOT_FOUND`. A resource of another participant is reported as not found.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/admin/sessions/{sessionId}/participants/{participantId}/model/diff")
    public ResponseEntity<ModelDiffResponse> inspectModelDiff(
            @Parameter(hidden = true) @AuthenticationPrincipal AdminPrincipal admin,
            @PathVariable("sessionId") UUID sessionId,
            @PathVariable("participantId") UUID participantId,
            @Parameter(description = "Older model version. Default - the parent of `to`.") @RequestParam(name = "from", required = false) UUID from,
            @Parameter(description = "Newer model version. Default - the current model.") @RequestParam(name = "to", required = false) UUID to) {
        return ResponseEntity.status(200).body(modelService.inspectModelDiff(admin.adminId(), sessionId, participantId, from, to));
    }

    /**
     * Inspector. Show the math for a participant's model (same two modes as the player route).
     * Operation {@code inspectDecisionTrace}: {@code GET /admin/sessions/{sessionId}/participants/{participantId}/model/trace}.
     */
    @Operation(operationId = "inspectDecisionTrace", summary = "Inspector. Show the math for a participant's model (same two modes as the player route).", security = {@SecurityRequirement(name = "adminCookie")})
    @ApiResponse(responseCode = "200", description = "Decision trace.")
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "`SESSION_NOT_FOUND`, `PARTICIPANT_NOT_FOUND`, `MODEL_NOT_FOUND`, `ATTEMPT_NOT_FOUND`, `TRAINING_JOB_NOT_FOUND` or `WORLD_NOT_FOUND`. A resource of another participant is reported as not found.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "422", description = "`OBSERVATION_SIZE_MISMATCH` or `OBSERVATION_OUT_OF_RANGE`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/admin/sessions/{sessionId}/participants/{participantId}/model/trace")
    public ResponseEntity<DecisionTraceResponse> inspectDecisionTrace(
            @Parameter(hidden = true) @AuthenticationPrincipal AdminPrincipal admin,
            @PathVariable("sessionId") UUID sessionId,
            @PathVariable("participantId") UUID participantId,
            @Parameter(description = "A model version of the same participant. Default - the current model.") @RequestParam(name = "modelId", required = false) UUID modelId,
            @Parameter(description = "Feature values in the order of the model's `observationKeys`, comma separated (for example `1,0,1,0`).") @RequestParam(name = "observation", required = false) @Size(min = 1, max = 16) List<@DecimalMin("-1") @DecimalMax("1") Double> observation,
            @Parameter(description = "Together with `stepNo` - trace a recorded step of this attempt.") @RequestParam(name = "attemptId", required = false) UUID attemptId,
            @RequestParam(name = "stepNo", required = false) @Min(1L) @Max(500L) Integer stepNo) {
        return ResponseEntity.status(200).body(modelService.inspectDecisionTrace(admin.adminId(), sessionId, participantId, modelId, observation, attemptId, stepNo));
    }
}
