package ua.nure.neurorobot.attempts.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ua.nure.neurorobot.attempts.dto.AttemptListResponse;
import ua.nure.neurorobot.attempts.dto.AttemptReplay;
import ua.nure.neurorobot.attempts.service.AttemptService;
import ua.nure.neurorobot.auth.service.AdminPrincipal;
import ua.nure.neurorobot.infra.error.ProblemDetail;
import ua.nure.neurorobot.infra.web.ApiPaths;

/**
 * Read-only inspector of a participant's attempts for the teacher. HTTP only: binds and validates the request, reads the principal, calls one
 * service method and returns its DTO (architecture section b.1).
 */
@RestController
@RequestMapping(ApiPaths.V1)
@Tag(name = "Attempts", description = "Module `attempts`. Scored runs and replays.")
public class AttemptInspectorController {

    private final AttemptService attemptService;

    /**
     * @param attemptService service of this module the routes delegate to
     */
    public AttemptInspectorController(AttemptService attemptService) {
        this.attemptService = attemptService;
    }

    /**
     * Inspector. A participant's scored attempts.
     * Operation {@code inspectAttempts}: {@code GET /admin/sessions/{sessionId}/participants/{participantId}/attempts}.
     */
    @Operation(operationId = "inspectAttempts", summary = "Inspector. A participant's scored attempts.", security = {@SecurityRequirement(name = "adminCookie")})
    @ApiResponse(responseCode = "200", description = "Attempts.")
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "`SESSION_NOT_FOUND`, `PARTICIPANT_NOT_FOUND`, `MODEL_NOT_FOUND`, `ATTEMPT_NOT_FOUND`, `TRAINING_JOB_NOT_FOUND` or `WORLD_NOT_FOUND`. A resource of another participant is reported as not found.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/admin/sessions/{sessionId}/participants/{participantId}/attempts")
    public ResponseEntity<AttemptListResponse> inspectAttempts(
            @Parameter(hidden = true) @AuthenticationPrincipal AdminPrincipal admin,
            @PathVariable("sessionId") UUID sessionId,
            @PathVariable("participantId") UUID participantId,
            @Parameter(description = "Only attempts of this stage.") @RequestParam(name = "stage", required = false) @Min(1L) @Max(5L) Integer stage) {
        return ResponseEntity.status(200).body(attemptService.inspectAttempts(admin.adminId(), sessionId, participantId, stage));
    }

    /**
     * Inspector. Step-by-step replay of a participant's attempt.
     * Operation {@code inspectAttemptReplay}: {@code GET /admin/sessions/{sessionId}/participants/{participantId}/attempts/{attemptId}/replay}.
     */
    @Operation(operationId = "inspectAttemptReplay", summary = "Inspector. Step-by-step replay of a participant's attempt.", security = {@SecurityRequirement(name = "adminCookie")})
    @ApiResponse(responseCode = "200", description = "Replay.")
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "`SESSION_NOT_FOUND`, `PARTICIPANT_NOT_FOUND`, `MODEL_NOT_FOUND`, `ATTEMPT_NOT_FOUND`, `TRAINING_JOB_NOT_FOUND` or `WORLD_NOT_FOUND`. A resource of another participant is reported as not found.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/admin/sessions/{sessionId}/participants/{participantId}/attempts/{attemptId}/replay")
    public ResponseEntity<AttemptReplay> inspectAttemptReplay(
            @Parameter(hidden = true) @AuthenticationPrincipal AdminPrincipal admin,
            @PathVariable("sessionId") UUID sessionId,
            @PathVariable("participantId") UUID participantId,
            @PathVariable("attemptId") UUID attemptId) {
        return ResponseEntity.status(200).body(attemptService.inspectAttemptReplay(admin.adminId(), sessionId, participantId, attemptId));
    }
}
