package ua.nure.neurorobot.auth.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ua.nure.neurorobot.auth.dto.CsrfTokenResponse;
import ua.nure.neurorobot.infra.error.ProblemDetail;
import ua.nure.neurorobot.infra.web.ApiPaths;

/**
 * CSRF bootstrap of the double-submit token. HTTP only: binds and validates the request, reads the principal, calls one
 * service method and returns its DTO (architecture section b.1).
 */
@RestController
@RequestMapping(ApiPaths.V1)
@Tag(name = "Auth", description = "Module `auth`. Admin login, CSRF, screen access.")
public class CsrfController {

    private static final String CSRF_COOKIE = "XSRF-TOKEN";

    /**
     * CSRF bootstrap. Sets the cookie XSRF-TOKEN and returns the same token.
     * Operation {@code getCsrfToken}: {@code GET /csrf}.
     */
    @Operation(operationId = "getCsrfToken", summary = "CSRF bootstrap. Sets the cookie XSRF-TOKEN and returns the same token.")
    @ApiResponse(responseCode = "200", description = "Token issued (or the current one repeated).", headers = {@Header(name = "Set-Cookie", description = "`XSRF-TOKEN=<token>; Secure; SameSite=Strict; Path=/` (not HttpOnly).", schema = @Schema(type = "string"))})
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/csrf")
    public ResponseEntity<CsrfTokenResponse> getCsrfToken(
            HttpServletRequest request) {
        CsrfToken token = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        if (token == null) {
            throw new IllegalStateException("CSRF protection is not active for this request");
        }
        // reading the value makes the repository write the cookie XSRF-TOKEN
        return ResponseEntity.ok(new CsrfTokenResponse(token.getToken(), token.getHeaderName(), CSRF_COOKIE));
    }
}
