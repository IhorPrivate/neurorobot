package ua.nure.neurorobot.attempts.controller;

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
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ua.nure.neurorobot.attempts.dto.AttemptListResponse;
import ua.nure.neurorobot.attempts.dto.AttemptReplay;
import ua.nure.neurorobot.attempts.dto.StartAttemptRequest;
import ua.nure.neurorobot.attempts.dto.StartAttemptResponse;
import ua.nure.neurorobot.attempts.service.AttemptService;
import ua.nure.neurorobot.auth.service.ParticipantPrincipal;
import ua.nure.neurorobot.infra.error.ProblemDetail;
import ua.nure.neurorobot.infra.web.ApiPaths;
import ua.nure.neurorobot.participants.service.CommandOutcome;

/**
 * Scored runs and replays of a participant. HTTP only: binds and validates the request, reads the principal, calls one
 * service method and returns its DTO (architecture section b.1).
 */
@RestController
@RequestMapping(ApiPaths.V1)
@Tag(name = "Attempts", description = "Module `attempts`. Scored runs and replays.")
public class AttemptController {

    private static final String IDEMPOTENT_REPLAY = "Idempotent-Replay";

    private final AttemptService attemptService;

    /**
     * @param attemptService service of this module the routes delegate to
     */
    public AttemptController(AttemptService attemptService) {
        this.attemptService = attemptService;
    }

    /**
     * Starts a scored run with the current model frozen. The server runs it tick by tick.
     * Operation {@code startAttempt}: {@code POST /player/attempts}.
     */
    @Operation(operationId = "startAttempt", summary = "Starts a scored run with the current model frozen. The server runs it tick by tick.", description = "The model version, the seed and the attempt number are fixed at start. Steps arrive as `attempt.step` events and the result as `attempt.finished`; both are also readable through the snapshot and the replay. The run continues if the client disconnects.", security = {@SecurityRequirement(name = "participantCookie")}, parameters = {@Parameter(name = "X-XSRF-TOKEN", in = ParameterIn.HEADER, required = true, description = "Value of the cookie `XSRF-TOKEN` (double-submit CSRF token).", schema = @Schema(type = "string", minLength = 16, maxLength = 128))})
    @ApiResponse(responseCode = "201", description = "Attempt started (status RUNNING).")
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "`STATE_VERSION_CONFLICT` (with `currentStateVersion`), `COMMAND_ID_REUSED`, or a guard of the session state machine - `SESSION_NOT_ACTIVE`, `SESSION_PAUSED`, `SESSION_FINISHED`, `STAGE_NOT_OPEN`, `ATTEMPT_RUNNING`, `TRAINING_ACTIVE`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "422", description = "`ATTEMPT_LIMIT_REACHED` (3 per stage) or `NO_MODEL`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/player/attempts")
    public ResponseEntity<StartAttemptResponse> startAttempt(
            @Parameter(hidden = true) @AuthenticationPrincipal ParticipantPrincipal participant,
            @Valid @RequestBody StartAttemptRequest request) {
        return respond(attemptService.startAttempt(participant.participantId(), request));
    }

    /**
     * The participant's own scored attempts, by stage and attempt number.
     * Operation {@code listAttempts}: {@code GET /player/attempts}.
     */
    @Operation(operationId = "listAttempts", summary = "The participant's own scored attempts, by stage and attempt number.", security = {@SecurityRequirement(name = "participantCookie")})
    @ApiResponse(responseCode = "200", description = "Attempts.")
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/player/attempts")
    public ResponseEntity<AttemptListResponse> listAttempts(
            @Parameter(hidden = true) @AuthenticationPrincipal ParticipantPrincipal participant,
            @Parameter(description = "Only attempts of this stage.") @RequestParam(name = "stage", required = false) @Min(1L) @Max(2L) Integer stage) { // SABOTAGE I08
        return ResponseEntity.status(200).body(attemptService.listAttempts(participant.participantId(), stage));
    }

    /**
     * Every recorded step of one own attempt, with the frozen model and the scene.
     * Operation {@code getAttemptReplay}: {@code GET /player/attempts/{attemptId}/replay}.
     */
    @Operation(operationId = "getAttemptReplay", summary = "Every recorded step of one own attempt, with the frozen model and the scene.", description = "For a RUNNING attempt it returns the steps recorded so far.", security = {@SecurityRequirement(name = "participantCookie")})
    @ApiResponse(responseCode = "200", description = "Replay.")
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "`SESSION_NOT_FOUND`, `PARTICIPANT_NOT_FOUND`, `MODEL_NOT_FOUND`, `ATTEMPT_NOT_FOUND`, `TRAINING_JOB_NOT_FOUND` or `WORLD_NOT_FOUND`. A resource of another participant is reported as not found.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/player/attempts/{attemptId}/replay")
    public ResponseEntity<AttemptReplay> getAttemptReplay(
            @Parameter(hidden = true) @AuthenticationPrincipal ParticipantPrincipal participant,
            @PathVariable("attemptId") UUID attemptId) {
        return ResponseEntity.status(200).body(attemptService.getAttemptReplay(participant.participantId(), attemptId));
    }

    private static <R> ResponseEntity<R> respond(CommandOutcome<R> outcome) {
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(outcome.status());
        if (outcome.replayed()) {
            builder.header(IDEMPOTENT_REPLAY, "true");
        }
        return builder.body(outcome.body());
    }
}
