package ua.nure.neurorobot.participants.controller;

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
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpHeaders;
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
import ua.nure.neurorobot.participants.dto.HeartbeatResponse;
import ua.nure.neurorobot.participants.dto.JoinRequest;
import ua.nure.neurorobot.participants.dto.JoinResponse;
import ua.nure.neurorobot.participants.dto.ParticipantCommandResponse;
import ua.nure.neurorobot.participants.dto.ReadyRequest;
import ua.nure.neurorobot.participants.dto.RecoverRequest;
import ua.nure.neurorobot.participants.dto.RecoverResponse;
import ua.nure.neurorobot.participants.dto.SessionLookupResponse;
import ua.nure.neurorobot.participants.dto.StageCompleteRequest;
import ua.nure.neurorobot.participants.service.CommandOutcome;
import ua.nure.neurorobot.participants.service.JoinResult;
import ua.nure.neurorobot.participants.service.ParticipantService;
import ua.nure.neurorobot.participants.service.RecoverResult;

/**
 * Session lookup, join, recovery, readiness and presence. HTTP only: binds and validates the request, reads the principal, calls one
 * service method and returns its DTO (architecture section b.1).
 */
@RestController
@RequestMapping(ApiPaths.V1)
@Tag(name = "Participants", description = "Module `participants`. Session lookup for joining, join, recovery, readiness, presence.")
public class ParticipantController {

    private static final String IDEMPOTENT_REPLAY = "Idempotent-Replay";

    private final ParticipantService participantService;

    /**
     * @param participantService service of this module the routes delegate to
     */
    public ParticipantController(ParticipantService participantService) {
        this.participantService = participantService;
    }

    /**
     * Public lookup for the join screen. Is this code valid and joinable, and which avatar options exist.
     * Operation {@code lookupSessionByCode}: {@code GET /sessions/by-code/{code}}.
     */
    @Operation(operationId = "lookupSessionByCode", summary = "Public lookup for the join screen. Is this code valid and joinable, and which avatar options exist.", description = "Limited to 90 requests per minute per client address.")
    @ApiResponse(responseCode = "200", description = "Session found.")
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "`SESSION_NOT_FOUND`, `PARTICIPANT_NOT_FOUND`, `MODEL_NOT_FOUND`, `ATTEMPT_NOT_FOUND`, `TRAINING_JOB_NOT_FOUND` or `WORLD_NOT_FOUND`. A resource of another participant is reported as not found.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/sessions/by-code/{code}")
    public ResponseEntity<SessionLookupResponse> lookupSessionByCode(
            @PathVariable("code") @Pattern(regexp = "^[A-HJ-NP-Z2-9]{6}$") String code) {
        return ResponseEntity.status(200).body(participantService.lookupSessionByCode(code));
    }

    /**
     * Joins a session by code without an account. Sets the cookie nr_player.
     * Operation {@code joinSession}: {@code POST /join}.
     */
    @Operation(operationId = "joinSession", summary = "Joins a session by code without an account. Sets the cookie nr_player.", description = "Creates the participant, its state, one stage row per level of the world, the initial model (through the models module) and the start budget (through the wallet module) in one transaction. Late joining is allowed while the session is ACTIVE. The recovery code is shown once. A retry with the same `commandId` and alias returns the same participant with a fresh token and a fresh recovery code. Limited to 40 requests per minute per client address.", parameters = {@Parameter(name = "X-XSRF-TOKEN", in = ParameterIn.HEADER, required = true, description = "Value of the cookie `XSRF-TOKEN` (double-submit CSRF token).", schema = @Schema(type = "string", minLength = 16, maxLength = 128))})
    @ApiResponse(responseCode = "201", description = "Joined.", headers = {@Header(name = "Set-Cookie", description = "`nr_player=<token>; HttpOnly; Secure; SameSite=Strict; Path=/`.", schema = @Schema(type = "string"))})
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "`SESSION_NOT_FOUND` (unknown code).", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "`ALIAS_TAKEN`, `SESSION_NOT_JOINABLE` (FINISHED or CANCELLED) or `COMMAND_ID_REUSED`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "422", description = "`ALIAS_REJECTED` (moderation list) or `SESSION_FULL`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/join")
    public ResponseEntity<JoinResponse> joinSession(
            @Valid @RequestBody JoinRequest request) {
        JoinResult result = participantService.joinSession(request);
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(201).header(HttpHeaders.SET_COOKIE, result.setCookie());
        if (result.replayed()) {
            builder.header(IDEMPOTENT_REPLAY, "true");
        }
        return builder.body(result.response());
    }

    /**
     * Returns to an existing participant with the personal recovery code. Rotates the token.
     * Operation {@code recoverParticipant}: {@code POST /recover}.
     */
    @Operation(operationId = "recoverParticipant", summary = "Returns to an existing participant with the personal recovery code. Rotates the token.", description = "The previous cookie stops working. The recovery code itself stays valid. Limited to 40 requests per minute per client address.", parameters = {@Parameter(name = "X-XSRF-TOKEN", in = ParameterIn.HEADER, required = true, description = "Value of the cookie `XSRF-TOKEN` (double-submit CSRF token).", schema = @Schema(type = "string", minLength = 16, maxLength = 128))})
    @ApiResponse(responseCode = "200", description = "Recovered.", headers = {@Header(name = "Set-Cookie", description = "`nr_player=<new token>; HttpOnly; Secure; SameSite=Strict; Path=/`.", schema = @Schema(type = "string"))})
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`RECOVERY_FAILED` (unknown session code or wrong recovery code; one answer for both).", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/recover")
    public ResponseEntity<RecoverResponse> recoverParticipant(
            @Valid @RequestBody RecoverRequest request) {
        RecoverResult result = participantService.recoverParticipant(request);
        return ResponseEntity.status(200).header(HttpHeaders.SET_COOKIE, result.setCookie()).body(result.response());
    }

    /**
     * Lobby readiness toggle (JOINED and READY).
     * Operation {@code setReady}: {@code POST /player/ready}.
     */
    @Operation(operationId = "setReady", summary = "Lobby readiness toggle (JOINED and READY).", security = {@SecurityRequirement(name = "participantCookie")}, parameters = {@Parameter(name = "X-XSRF-TOKEN", in = ParameterIn.HEADER, required = true, description = "Value of the cookie `XSRF-TOKEN` (double-submit CSRF token).", schema = @Schema(type = "string", minLength = 16, maxLength = 128))})
    @ApiResponse(responseCode = "200", description = "Status stored.")
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "`STATE_VERSION_CONFLICT`, `COMMAND_ID_REUSED` or `SESSION_NOT_IN_LOBBY`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/player/ready")
    public ResponseEntity<ParticipantCommandResponse> setReady(
            @Parameter(hidden = true) @AuthenticationPrincipal ParticipantPrincipal participant,
            @Valid @RequestBody ReadyRequest request) {
        return respond(participantService.setReady(participant.participantId(), request));
    }

    /**
     * Presence signal every 15 s; also returns the current versions so that a client with a dead socket notices a gap.
     * Operation {@code heartbeat}: {@code POST /player/heartbeat}.
     */
    @Operation(operationId = "heartbeat", summary = "Presence signal every 15 s; also returns the current versions so that a client with a dead socket notices a gap.", description = "Not a versioned command. A participant without a heartbeat or socket for 45 s is shown offline.", security = {@SecurityRequirement(name = "participantCookie")}, parameters = {@Parameter(name = "X-XSRF-TOKEN", in = ParameterIn.HEADER, required = true, description = "Value of the cookie `XSRF-TOKEN` (double-submit CSRF token).", schema = @Schema(type = "string", minLength = 16, maxLength = 128))})
    @ApiResponse(responseCode = "200", description = "Presence recorded.")
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/player/heartbeat")
    public ResponseEntity<HeartbeatResponse> heartbeat(
            @Parameter(hidden = true) @AuthenticationPrincipal ParticipantPrincipal participant) {
        return ResponseEntity.status(200).body(participantService.heartbeat(participant.participantId()));
    }

    /**
     * The participant declares the current stage done and waits for the teacher (stage OPEN to WAITING).
     * Operation {@code completeStage}: {@code POST /player/stage/complete}.
     */
    @Operation(operationId = "completeStage", summary = "The participant declares the current stage done and waits for the teacher (stage OPEN to WAITING).", description = "Not reversible for that stage. Happens automatically when the last allowed attempt is settled.", security = {@SecurityRequirement(name = "participantCookie")}, parameters = {@Parameter(name = "X-XSRF-TOKEN", in = ParameterIn.HEADER, required = true, description = "Value of the cookie `XSRF-TOKEN` (double-submit CSRF token).", schema = @Schema(type = "string", minLength = 16, maxLength = 128))})
    @ApiResponse(responseCode = "200", description = "Stage marked WAITING.")
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "`STATE_VERSION_CONFLICT` (with `currentStateVersion`), `COMMAND_ID_REUSED`, or a guard of the session state machine - `SESSION_NOT_ACTIVE`, `SESSION_PAUSED`, `SESSION_FINISHED`, `STAGE_NOT_OPEN`, `ATTEMPT_RUNNING`, `TRAINING_ACTIVE`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/player/stage/complete")
    public ResponseEntity<ParticipantCommandResponse> completeStage(
            @Parameter(hidden = true) @AuthenticationPrincipal ParticipantPrincipal participant,
            @Valid @RequestBody StageCompleteRequest request) {
        return respond(participantService.completeStage(participant.participantId(), request));
    }

    private static <R> ResponseEntity<R> respond(CommandOutcome<R> outcome) {
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(outcome.status());
        if (outcome.replayed()) {
            builder.header(IDEMPOTENT_REPLAY, "true");
        }
        return builder.body(outcome.body());
    }
}
