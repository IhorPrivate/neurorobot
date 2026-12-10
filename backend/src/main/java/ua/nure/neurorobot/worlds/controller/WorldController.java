package ua.nure.neurorobot.worlds.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ua.nure.neurorobot.infra.error.ProblemDetail;
import ua.nure.neurorobot.infra.web.ApiPaths;
import ua.nure.neurorobot.worlds.dto.WorldListResponse;
import ua.nure.neurorobot.worlds.service.WorldCatalogService;

/**
 * Installed worlds a teacher can choose from. HTTP only: binds and validates the request, reads the principal, calls one
 * service method and returns its DTO (architecture section b.1).
 */
@RestController
@RequestMapping(ApiPaths.V1)
@Tag(name = "Worlds", description = "Module `worlds`. Installed thematic worlds.")
public class WorldController {

    private final WorldCatalogService worldCatalogService;

    /**
     * @param worldCatalogService service of this module the routes delegate to
     */
    public WorldController(WorldCatalogService worldCatalogService) {
        this.worldCatalogService = worldCatalogService;
    }

    /**
     * Installed active worlds the teacher can choose from.
     * Operation {@code listWorlds}: {@code GET /admin/worlds}.
     */
    @Operation(operationId = "listWorlds", summary = "Installed active worlds the teacher can choose from.", security = {@SecurityRequirement(name = "adminCookie")})
    @ApiResponse(responseCode = "200", description = "Worlds, ordered by title.")
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/admin/worlds")
    public ResponseEntity<WorldListResponse> listWorlds() {
        return ResponseEntity.status(200).body(worldCatalogService.listWorlds());
    }
}
