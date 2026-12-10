package ua.nure.neurorobot.sync.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ua.nure.neurorobot.auth.service.ParticipantPrincipal;
import ua.nure.neurorobot.infra.error.ProblemDetail;
import ua.nure.neurorobot.infra.web.ApiPaths;
import ua.nure.neurorobot.sync.dto.PlayerSnapshot;
import ua.nure.neurorobot.sync.service.PlayerSnapshotService;

/**
 * Authoritative snapshot of a participant. HTTP only: binds and validates the request, reads the principal, calls one
 * service method and returns its DTO (architecture section b.1).
 */
@RestController
@RequestMapping(ApiPaths.V1)
@Tag(name = "Sync", description = "Module `sync`. Authoritative snapshots for reconnect - player, teacher dashboard, projector.")
public class PlayerSnapshotController {

    private final PlayerSnapshotService playerSnapshotService;

    /**
     * @param playerSnapshotService service of this module the routes delegate to
     */
    public PlayerSnapshotController(PlayerSnapshotService playerSnapshotService) {
        this.playerSnapshotService = playerSnapshotService;
    }

    /**
     * Full authoritative state of the participant, for first load, reconnect and event gaps.
     * Operation {@code getPlayerSnapshot}: {@code GET /player/me/snapshot}.
     */
    @Operation(operationId = "getPlayerSnapshot", summary = "Full authoritative state of the participant, for first load, reconnect and event gaps.", security = {@SecurityRequirement(name = "participantCookie")})
    @ApiResponse(responseCode = "200", description = "Snapshot.")
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/player/me/snapshot")
    public ResponseEntity<PlayerSnapshot> getPlayerSnapshot(
            @Parameter(hidden = true) @AuthenticationPrincipal ParticipantPrincipal participant) {
        return ResponseEntity.status(200).body(playerSnapshotService.getPlayerSnapshot(participant.participantId()));
    }
}
