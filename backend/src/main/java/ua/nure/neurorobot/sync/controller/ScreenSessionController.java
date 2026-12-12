package ua.nure.neurorobot.sync.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ua.nure.neurorobot.auth.service.NrPrincipal;
import ua.nure.neurorobot.infra.error.ProblemDetail;
import ua.nure.neurorobot.infra.web.ApiPaths;
import ua.nure.neurorobot.sync.dto.ScreenSessionResponse;
import ua.nure.neurorobot.sync.service.ScreenSessionService;

/**
 * Authoritative projector view of a session. HTTP only: binds and validates the request, reads the principal, calls one
 * service method and returns its DTO (architecture section b.1).
 */
@RestController
@RequestMapping(ApiPaths.V1)
@Tag(name = "Sync", description = "Module `sync`. Authoritative snapshots for reconnect - player, teacher dashboard, projector.")
public class ScreenSessionController {

    private final ScreenSessionService screenSessionService;

    /**
     * @param screenSessionService service of this module the routes delegate to
     */
    public ScreenSessionController(ScreenSessionService screenSessionService) {
        this.screenSessionService = screenSessionService;
    }

    /**
     * What the projector needs besides the leaderboard. Session state, join URL for the QR code, head count.
     * Operation {@code getScreenSession}: {@code GET /screen/{sessionId}/session}.
     */
    @Operation(operationId = "getScreenSession", summary = "What the projector needs besides the leaderboard. Session state, join URL for the QR code, head count.", security = {@SecurityRequirement(name = "screenCookie"), @SecurityRequirement(name = "adminCookie")})
    @ApiResponse(responseCode = "200", description = "Public session view.")
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "`SESSION_NOT_FOUND`, `PARTICIPANT_NOT_FOUND`, `MODEL_NOT_FOUND`, `ATTEMPT_NOT_FOUND`, `TRAINING_JOB_NOT_FOUND` or `WORLD_NOT_FOUND`. A resource of another participant is reported as not found.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/screen/{sessionId}/session")
    public ResponseEntity<ScreenSessionResponse> getScreenSession(
            @Parameter(hidden = true) @AuthenticationPrincipal NrPrincipal caller,
            @PathVariable("sessionId") UUID sessionId) {
        return ResponseEntity.status(200).body(screenSessionService.getScreenSession(caller, sessionId));
    }
}
