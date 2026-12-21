package ua.nure.neurorobot.sessions.controller;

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
import ua.nure.neurorobot.auth.service.AdminPrincipal;
import ua.nure.neurorobot.infra.error.ProblemDetail;
import ua.nure.neurorobot.infra.web.ApiPaths;
import ua.nure.neurorobot.sessions.dto.PresentationCommandRequest;
import ua.nure.neurorobot.sessions.dto.PresentationDto;
import ua.nure.neurorobot.sessions.service.PresentationOutcome;
import ua.nure.neurorobot.sessions.service.SessionPresentationService;

/**
 * The teacher's presentation command and its read (lesson slides on the projector). HTTP only: binds and validates the request, reads
 * the principal, calls one service method and returns its DTO (architecture section b.1).
 */
@RestController
@RequestMapping(ApiPaths.V1)
@Tag(name = "Sessions", description = "Module `sessions`. Session life cycle and teacher commands.")
public class SessionPresentationController {

    private static final String IDEMPOTENT_REPLAY = "Idempotent-Replay";

    private final SessionPresentationService presentations;

    /**
     * @param presentations service of this module the route delegates to
     */
    public SessionPresentationController(SessionPresentationService presentations) {
        this.presentations = presentations;
    }

    /**
     * The lesson presentation on the projector of the teacher's session.
     * Operation {@code getPresentation}: {@code GET /admin/sessions/{sessionId}/presentation}.
     *
     * @param admin     the authenticated teacher
     * @param sessionId the session; must belong to the teacher
     * @return the stored presentation; slide null when none is shown or the session is FINISHED or CANCELLED
     */
    @Operation(operationId = "getPresentation", summary = "The lesson presentation on the projector of the teacher's session.", description = "Read by the lecturer's remote. Only the admin cookie is read on `/admin/**`: the projector's (screen) or a player's cookie alone gives `401 UNAUTHENTICATED`; `403 FORBIDDEN` is a session of another teacher.", security = {@SecurityRequirement(name = "adminCookie")})
    @ApiResponse(responseCode = "200", description = "The presentation of the session.")
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the admin cookie is missing, expired or revoked; the projector's (screen) or a player's cookie alone is no principal here.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (a session of another teacher).", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "`SESSION_NOT_FOUND`, `PARTICIPANT_NOT_FOUND`, `MODEL_NOT_FOUND`, `ATTEMPT_NOT_FOUND`, `TRAINING_JOB_NOT_FOUND` or `WORLD_NOT_FOUND`. A resource of another participant is reported as not found.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/admin/sessions/{sessionId}/presentation")
    public ResponseEntity<PresentationDto> getPresentation(
            @Parameter(hidden = true) @AuthenticationPrincipal AdminPrincipal admin,
            @PathVariable("sessionId") UUID sessionId) {
        return ResponseEntity.ok(presentations.ownedPresentation(admin.adminId(), sessionId));
    }

    /**
     * Shows a slide of the lesson presentation on the projector of the session, or takes the presentation off.
     * Operation {@code setPresentation}: {@code POST /admin/sessions/{sessionId}/presentation}.
     *
     * @param admin     the authenticated teacher
     * @param sessionId the session
     * @param request   command id, the presentation version the client saw, the slide (null: off)
     * @return the presentation after the command; header {@code Idempotent-Replay: true} on a replay
     */
    @Operation(operationId = "setPresentation", summary = "Shows a slide of the lesson presentation on the projector of the session, or takes the presentation off.", description = "`slideIndex` null takes the presentation off. `expectedStateVersion` is compared with `PresentationDto.version`; the session version does not change. Allowed while the session is LOBBY or ACTIVE, paused or not. Only the admin cookie is read on `/admin/**`: the projector's (screen) or a player's cookie alone gives `401 UNAUTHENTICATED`; `403 FORBIDDEN` is a session of another teacher.", security = {@SecurityRequirement(name = "adminCookie")}, parameters = {@Parameter(name = "X-XSRF-TOKEN", in = ParameterIn.HEADER, required = true, description = "Value of the cookie `XSRF-TOKEN` (double-submit CSRF token).", schema = @Schema(type = "string", minLength = 16, maxLength = 128))})
    @ApiResponse(responseCode = "200", description = "Command applied (or replayed); the presentation after it.", headers = {@Header(name = "Idempotent-Replay", description = "Present with value `true` when a stored response is returned again.", schema = @Schema(type = "boolean"))})
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the admin cookie is missing, expired or revoked; the projector's (screen) or a player's cookie alone is no principal here.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (a session of another teacher) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "`SESSION_NOT_FOUND`, `PARTICIPANT_NOT_FOUND`, `MODEL_NOT_FOUND`, `ATTEMPT_NOT_FOUND`, `TRAINING_JOB_NOT_FOUND` or `WORLD_NOT_FOUND`. A resource of another participant is reported as not found.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "`STATE_VERSION_CONFLICT` (with `currentStateVersion`, the presentation version), `COMMAND_ID_REUSED` or `SESSION_FINISHED` (the session is FINISHED or CANCELLED).", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/admin/sessions/{sessionId}/presentation")
    public ResponseEntity<PresentationDto> setPresentation(
            @Parameter(hidden = true) @AuthenticationPrincipal AdminPrincipal admin,
            @PathVariable("sessionId") UUID sessionId,
            @Valid @RequestBody PresentationCommandRequest request) {
        PresentationOutcome outcome = presentations.setPresentation(admin.adminId(), sessionId, request);
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok();
        if (outcome.replayed()) {
            builder.header(IDEMPOTENT_REPLAY, "true");
        }
        return builder.body(outcome.presentation());
    }
}
