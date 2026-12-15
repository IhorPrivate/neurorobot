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
import ua.nure.neurorobot.sessions.dto.AdminSessionListResponse;
import ua.nure.neurorobot.sessions.dto.CreateSessionRequest;
import ua.nure.neurorobot.sessions.dto.CreateSessionResponse;
import ua.nure.neurorobot.sessions.dto.PauseSessionRequest;
import ua.nure.neurorobot.sessions.dto.ScreenTokenResponse;
import ua.nure.neurorobot.sessions.dto.SessionCommandRequest;
import ua.nure.neurorobot.sessions.dto.SessionSnapshot;
import ua.nure.neurorobot.sessions.dto.UnlockStageRequest;
import ua.nure.neurorobot.sessions.service.SessionCommandOutcome;
import ua.nure.neurorobot.sessions.service.SessionService;

/**
 * Session life cycle and teacher commands. HTTP only: binds and validates the request, reads the principal, calls one
 * service method and returns its DTO (architecture section b.1).
 */
@RestController
@RequestMapping(ApiPaths.V1)
@Tag(name = "Sessions", description = "Module `sessions`. Session life cycle and teacher commands.")
public class SessionController {

    private static final String IDEMPOTENT_REPLAY = "Idempotent-Replay";

    private final SessionService sessionService;

    /**
     * @param sessionService service of this module the routes delegate to
     */
    public SessionController(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    /**
     * Creates a session in LOBBY with its join code and the read-only screen token.
     * Operation {@code createSession}: {@code POST /admin/sessions}.
     */
    @Operation(operationId = "createSession", summary = "Creates a session in LOBBY with its join code and the read-only screen token.", description = "The screen token is returned only here and by `rotateScreenToken`.", security = {@SecurityRequirement(name = "adminCookie")}, parameters = {@Parameter(name = "X-XSRF-TOKEN", in = ParameterIn.HEADER, required = true, description = "Value of the cookie `XSRF-TOKEN` (double-submit CSRF token).", schema = @Schema(type = "string", minLength = 16, maxLength = 128))})
    @ApiResponse(responseCode = "201", description = "Session created.")
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "`WORLD_NOT_FOUND`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "`ACTIVE_SESSION_EXISTS` (one live session per admin) or `COMMAND_ID_REUSED`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "422", description = "`WORLD_NOT_ACTIVE`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/admin/sessions")
    public ResponseEntity<CreateSessionResponse> createSession(
            @Parameter(hidden = true) @AuthenticationPrincipal AdminPrincipal admin,
            @Valid @RequestBody CreateSessionRequest request) {
        return ResponseEntity.status(201).body(sessionService.createSession(admin.adminId(), request));
    }

    /**
     * The teacher's sessions, newest first (at most 20); the live one, if any, is first.
     * Operation {@code listAdminSessions}: {@code GET /admin/sessions}.
     */
    @Operation(operationId = "listAdminSessions", summary = "The teacher's sessions, newest first (at most 20); the live one, if any, is first.", security = {@SecurityRequirement(name = "adminCookie")})
    @ApiResponse(responseCode = "200", description = "Sessions of this admin.")
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/admin/sessions")
    public ResponseEntity<AdminSessionListResponse> listAdminSessions(
            @Parameter(hidden = true) @AuthenticationPrincipal AdminPrincipal admin) {
        return ResponseEntity.status(200).body(sessionService.listAdminSessions(admin.adminId()));
    }

    /**
     * LOBBY to ACTIVE, stage 1. Opens stage 1 for every participant.
     * Operation {@code startSession}: {@code POST /admin/sessions/{sessionId}/start}.
     */
    @Operation(operationId = "startSession", summary = "LOBBY to ACTIVE, stage 1. Opens stage 1 for every participant.", security = {@SecurityRequirement(name = "adminCookie")}, parameters = {@Parameter(name = "X-XSRF-TOKEN", in = ParameterIn.HEADER, required = true, description = "Value of the cookie `XSRF-TOKEN` (double-submit CSRF token).", schema = @Schema(type = "string", minLength = 16, maxLength = 128))})
    @ApiResponse(responseCode = "200", description = "Command applied (or replayed); the session after it.", headers = {@Header(name = "Idempotent-Replay", description = "Present with value `true` when a stored response is returned again.", schema = @Schema(type = "boolean"))})
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "`SESSION_NOT_FOUND`, `PARTICIPANT_NOT_FOUND`, `MODEL_NOT_FOUND`, `ATTEMPT_NOT_FOUND`, `TRAINING_JOB_NOT_FOUND` or `WORLD_NOT_FOUND`. A resource of another participant is reported as not found.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "`STATE_VERSION_CONFLICT` (with `currentStateVersion`), `COMMAND_ID_REUSED` or `ILLEGAL_TRANSITION` (the command is not allowed in the current session state).", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/admin/sessions/{sessionId}/start")
    public ResponseEntity<SessionSnapshot> startSession(
            @Parameter(hidden = true) @AuthenticationPrincipal AdminPrincipal admin,
            @PathVariable("sessionId") UUID sessionId,
            @Valid @RequestBody SessionCommandRequest request) {
        return respond(sessionService.startSession(admin.adminId(), sessionId, request));
    }

    /**
     * Global pause. Freezes simulations, training, purchases and model edits.
     * Operation {@code pauseSession}: {@code POST /admin/sessions/{sessionId}/pause}.
     */
    @Operation(operationId = "pauseSession", summary = "Global pause. Freezes simulations, training, purchases and model edits.", security = {@SecurityRequirement(name = "adminCookie")}, parameters = {@Parameter(name = "X-XSRF-TOKEN", in = ParameterIn.HEADER, required = true, description = "Value of the cookie `XSRF-TOKEN` (double-submit CSRF token).", schema = @Schema(type = "string", minLength = 16, maxLength = 128))})
    @ApiResponse(responseCode = "200", description = "Command applied (or replayed); the session after it.", headers = {@Header(name = "Idempotent-Replay", description = "Present with value `true` when a stored response is returned again.", schema = @Schema(type = "boolean"))})
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "`SESSION_NOT_FOUND`, `PARTICIPANT_NOT_FOUND`, `MODEL_NOT_FOUND`, `ATTEMPT_NOT_FOUND`, `TRAINING_JOB_NOT_FOUND` or `WORLD_NOT_FOUND`. A resource of another participant is reported as not found.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "`STATE_VERSION_CONFLICT` (with `currentStateVersion`), `COMMAND_ID_REUSED` or `ILLEGAL_TRANSITION` (the command is not allowed in the current session state).", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/admin/sessions/{sessionId}/pause")
    public ResponseEntity<SessionSnapshot> pauseSession(
            @Parameter(hidden = true) @AuthenticationPrincipal AdminPrincipal admin,
            @PathVariable("sessionId") UUID sessionId,
            @Valid @RequestBody PauseSessionRequest request) {
        return respond(sessionService.pauseSession(admin.adminId(), sessionId, request));
    }

    /**
     * Ends the pause; frozen simulations and training continue from their checkpoints.
     * Operation {@code resumeSession}: {@code POST /admin/sessions/{sessionId}/resume}.
     */
    @Operation(operationId = "resumeSession", summary = "Ends the pause; frozen simulations and training continue from their checkpoints.", security = {@SecurityRequirement(name = "adminCookie")}, parameters = {@Parameter(name = "X-XSRF-TOKEN", in = ParameterIn.HEADER, required = true, description = "Value of the cookie `XSRF-TOKEN` (double-submit CSRF token).", schema = @Schema(type = "string", minLength = 16, maxLength = 128))})
    @ApiResponse(responseCode = "200", description = "Command applied (or replayed); the session after it.", headers = {@Header(name = "Idempotent-Replay", description = "Present with value `true` when a stored response is returned again.", schema = @Schema(type = "boolean"))})
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "`SESSION_NOT_FOUND`, `PARTICIPANT_NOT_FOUND`, `MODEL_NOT_FOUND`, `ATTEMPT_NOT_FOUND`, `TRAINING_JOB_NOT_FOUND` or `WORLD_NOT_FOUND`. A resource of another participant is reported as not found.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "`STATE_VERSION_CONFLICT` (with `currentStateVersion`), `COMMAND_ID_REUSED` or `ILLEGAL_TRANSITION` (the command is not allowed in the current session state).", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/admin/sessions/{sessionId}/resume")
    public ResponseEntity<SessionSnapshot> resumeSession(
            @Parameter(hidden = true) @AuthenticationPrincipal AdminPrincipal admin,
            @PathVariable("sessionId") UUID sessionId,
            @Valid @RequestBody SessionCommandRequest request) {
        return respond(sessionService.resumeSession(admin.adminId(), sessionId, request));
    }

    /**
     * Closes the current stage for everyone and opens the next one.
     * Operation {@code unlockStage}: {@code POST /admin/sessions/{sessionId}/unlock}.
     */
    @Operation(operationId = "unlockStage", summary = "Closes the current stage for everyone and opens the next one.", description = "Allowed while paused (the session stays paused). Running scored attempts of the closed stage become `ABORTED` (`STAGE_CLOSED`); best scores already reached are kept. Running training jobs stop at the next episode boundary and are finalised with the episodes done.", security = {@SecurityRequirement(name = "adminCookie")}, parameters = {@Parameter(name = "X-XSRF-TOKEN", in = ParameterIn.HEADER, required = true, description = "Value of the cookie `XSRF-TOKEN` (double-submit CSRF token).", schema = @Schema(type = "string", minLength = 16, maxLength = 128))})
    @ApiResponse(responseCode = "200", description = "Command applied (or replayed); the session after it.", headers = {@Header(name = "Idempotent-Replay", description = "Present with value `true` when a stored response is returned again.", schema = @Schema(type = "boolean"))})
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "`SESSION_NOT_FOUND`, `PARTICIPANT_NOT_FOUND`, `MODEL_NOT_FOUND`, `ATTEMPT_NOT_FOUND`, `TRAINING_JOB_NOT_FOUND` or `WORLD_NOT_FOUND`. A resource of another participant is reported as not found.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "`STATE_VERSION_CONFLICT` (with `currentStateVersion`), `COMMAND_ID_REUSED` or `ILLEGAL_TRANSITION` (the command is not allowed in the current session state).", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/admin/sessions/{sessionId}/unlock")
    public ResponseEntity<SessionSnapshot> unlockStage(
            @Parameter(hidden = true) @AuthenticationPrincipal AdminPrincipal admin,
            @PathVariable("sessionId") UUID sessionId,
            @Valid @RequestBody UnlockStageRequest request) {
        return respond(sessionService.unlockStage(admin.adminId(), sessionId, request));
    }

    /**
     * Ends the session and freezes the final leaderboard.
     * Operation {@code finishSession}: {@code POST /admin/sessions/{sessionId}/finish}.
     */
    @Operation(operationId = "finishSession", summary = "Ends the session and freezes the final leaderboard.", description = "Allowed from ACTIVE (paused or not). Running attempts become `ABORTED` (`SESSION_FINISHED`); running training jobs are cancelled.", security = {@SecurityRequirement(name = "adminCookie")}, parameters = {@Parameter(name = "X-XSRF-TOKEN", in = ParameterIn.HEADER, required = true, description = "Value of the cookie `XSRF-TOKEN` (double-submit CSRF token).", schema = @Schema(type = "string", minLength = 16, maxLength = 128))})
    @ApiResponse(responseCode = "200", description = "Command applied (or replayed); the session after it.", headers = {@Header(name = "Idempotent-Replay", description = "Present with value `true` when a stored response is returned again.", schema = @Schema(type = "boolean"))})
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "`SESSION_NOT_FOUND`, `PARTICIPANT_NOT_FOUND`, `MODEL_NOT_FOUND`, `ATTEMPT_NOT_FOUND`, `TRAINING_JOB_NOT_FOUND` or `WORLD_NOT_FOUND`. A resource of another participant is reported as not found.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "`STATE_VERSION_CONFLICT` (with `currentStateVersion`), `COMMAND_ID_REUSED` or `ILLEGAL_TRANSITION` (the command is not allowed in the current session state).", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/admin/sessions/{sessionId}/finish")
    public ResponseEntity<SessionSnapshot> finishSession(
            @Parameter(hidden = true) @AuthenticationPrincipal AdminPrincipal admin,
            @PathVariable("sessionId") UUID sessionId,
            @Valid @RequestBody SessionCommandRequest request) {
        return respond(sessionService.finishSession(admin.adminId(), sessionId, request));
    }

    /**
     * Abandons a LOBBY or ACTIVE session without a final table, so that a new one can be created.
     * Operation {@code cancelSession}: {@code POST /admin/sessions/{sessionId}/cancel}.
     */
    @Operation(operationId = "cancelSession", summary = "Abandons a LOBBY or ACTIVE session without a final table, so that a new one can be created.", security = {@SecurityRequirement(name = "adminCookie")}, parameters = {@Parameter(name = "X-XSRF-TOKEN", in = ParameterIn.HEADER, required = true, description = "Value of the cookie `XSRF-TOKEN` (double-submit CSRF token).", schema = @Schema(type = "string", minLength = 16, maxLength = 128))})
    @ApiResponse(responseCode = "200", description = "Command applied (or replayed); the session after it.", headers = {@Header(name = "Idempotent-Replay", description = "Present with value `true` when a stored response is returned again.", schema = @Schema(type = "boolean"))})
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "`SESSION_NOT_FOUND`, `PARTICIPANT_NOT_FOUND`, `MODEL_NOT_FOUND`, `ATTEMPT_NOT_FOUND`, `TRAINING_JOB_NOT_FOUND` or `WORLD_NOT_FOUND`. A resource of another participant is reported as not found.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "`STATE_VERSION_CONFLICT` (with `currentStateVersion`), `COMMAND_ID_REUSED` or `ILLEGAL_TRANSITION` (the command is not allowed in the current session state).", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/admin/sessions/{sessionId}/cancel")
    public ResponseEntity<SessionSnapshot> cancelSession(
            @Parameter(hidden = true) @AuthenticationPrincipal AdminPrincipal admin,
            @PathVariable("sessionId") UUID sessionId,
            @Valid @RequestBody SessionCommandRequest request) {
        return respond(sessionService.cancelSession(admin.adminId(), sessionId, request));
    }

    /**
     * Issues a new screen token and URL; the previous token and its cookies stop working.
     * Operation {@code rotateScreenToken}: {@code POST /admin/sessions/{sessionId}/screen-token}.
     */
    @Operation(operationId = "rotateScreenToken", summary = "Issues a new screen token and URL; the previous token and its cookies stop working.", security = {@SecurityRequirement(name = "adminCookie")}, parameters = {@Parameter(name = "X-XSRF-TOKEN", in = ParameterIn.HEADER, required = true, description = "Value of the cookie `XSRF-TOKEN` (double-submit CSRF token).", schema = @Schema(type = "string", minLength = 16, maxLength = 128))})
    @ApiResponse(responseCode = "200", description = "New screen token.")
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "`SESSION_NOT_FOUND`, `PARTICIPANT_NOT_FOUND`, `MODEL_NOT_FOUND`, `ATTEMPT_NOT_FOUND`, `TRAINING_JOB_NOT_FOUND` or `WORLD_NOT_FOUND`. A resource of another participant is reported as not found.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "`SESSION_FINISHED` (the session is FINISHED or CANCELLED).", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/admin/sessions/{sessionId}/screen-token")
    public ResponseEntity<ScreenTokenResponse> rotateScreenToken(
            @Parameter(hidden = true) @AuthenticationPrincipal AdminPrincipal admin,
            @PathVariable("sessionId") UUID sessionId) {
        return ResponseEntity.status(200).body(sessionService.rotateScreenToken(admin.adminId(), sessionId));
    }

    private static ResponseEntity<SessionSnapshot> respond(SessionCommandOutcome outcome) {
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok();
        if (outcome.replayed()) {
            builder.header(IDEMPOTENT_REPLAY, "true");
        }
        return builder.body(outcome.session());
    }
}
