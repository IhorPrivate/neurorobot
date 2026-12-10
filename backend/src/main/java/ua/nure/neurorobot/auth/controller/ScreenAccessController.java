package ua.nure.neurorobot.auth.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ua.nure.neurorobot.auth.dto.ScreenAccessRequest;
import ua.nure.neurorobot.auth.dto.ScreenAccessResponse;
import ua.nure.neurorobot.auth.service.ScreenAccessResult;
import ua.nure.neurorobot.auth.service.ScreenAccessService;
import ua.nure.neurorobot.infra.error.ProblemDetail;
import ua.nure.neurorobot.infra.web.ApiPaths;

/**
 * Exchange of the screen token for the screen cookie. HTTP only: binds and validates the request, reads the principal, calls one
 * service method and returns its DTO (architecture section b.1).
 */
@RestController
@RequestMapping(ApiPaths.V1)
@Tag(name = "Auth", description = "Module `auth`. Admin login, CSRF, screen access.")
public class ScreenAccessController {

    private final ScreenAccessService screenAccessService;

    /**
     * @param screenAccessService service of this module the routes delegate to
     */
    public ScreenAccessController(ScreenAccessService screenAccessService) {
        this.screenAccessService = screenAccessService;
    }

    /**
     * Exchanges the read-only screen token (from the screen URL) for the cookie nr_screen.
     * Operation {@code openScreenAccess}: {@code POST /screen/{sessionId}/access}.
     */
    @Operation(operationId = "openScreenAccess", summary = "Exchanges the read-only screen token (from the screen URL) for the cookie nr_screen.", parameters = {@Parameter(name = "X-XSRF-TOKEN", in = ParameterIn.HEADER, required = true, description = "Value of the cookie `XSRF-TOKEN` (double-submit CSRF token).", schema = @Schema(type = "string", minLength = 16, maxLength = 128))})
    @ApiResponse(responseCode = "200", description = "Screen access granted.", headers = {@Header(name = "Set-Cookie", description = "`nr_screen=<token>; HttpOnly; Secure; SameSite=Strict; Path=/`.", schema = @Schema(type = "string"))})
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`SCREEN_TOKEN_INVALID` (unknown session, wrong or rotated token; one answer for all).", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/screen/{sessionId}/access")
    public ResponseEntity<ScreenAccessResponse> openScreenAccess(
            @PathVariable("sessionId") UUID sessionId,
            @Valid @RequestBody ScreenAccessRequest request) {
        ScreenAccessResult result = screenAccessService.openScreenAccess(sessionId, request);
        return ResponseEntity.status(200).header(HttpHeaders.SET_COOKIE, result.setCookie()).body(result.response());
    }
}
