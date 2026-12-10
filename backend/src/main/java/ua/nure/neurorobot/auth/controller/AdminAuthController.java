package ua.nure.neurorobot.auth.controller;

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
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ua.nure.neurorobot.auth.dto.AdminLoginRequest;
import ua.nure.neurorobot.auth.dto.AdminMeResponse;
import ua.nure.neurorobot.auth.service.AdminAuthService;
import ua.nure.neurorobot.auth.service.AdminLoginResult;
import ua.nure.neurorobot.auth.service.AdminPrincipal;
import ua.nure.neurorobot.infra.error.ProblemDetail;
import ua.nure.neurorobot.infra.web.ApiPaths;

/**
 * Teacher login, logout and identity. HTTP only: binds and validates the request, reads the principal, calls one
 * service method and returns its DTO (architecture section b.1).
 */
@RestController
@RequestMapping(ApiPaths.V1)
@Tag(name = "Auth", description = "Module `auth`. Admin login, CSRF, screen access.")
public class AdminAuthController {

    private final AdminAuthService adminAuthService;

    /**
     * @param adminAuthService service of this module the routes delegate to
     */
    public AdminAuthController(AdminAuthService adminAuthService) {
        this.adminAuthService = adminAuthService;
    }

    /**
     * Teacher login. Sets the cookie nr_admin.
     * Operation {@code adminLogin}: {@code POST /admin/login}.
     */
    @Operation(operationId = "adminLogin", summary = "Teacher login. Sets the cookie nr_admin.", description = "Limited to 5 attempts per minute per client address; the answer never tells whether the user name exists.", parameters = {@Parameter(name = "X-XSRF-TOKEN", in = ParameterIn.HEADER, required = true, description = "Value of the cookie `XSRF-TOKEN` (double-submit CSRF token).", schema = @Schema(type = "string", minLength = 16, maxLength = 128))})
    @ApiResponse(responseCode = "200", description = "Logged in.", headers = {@Header(name = "Set-Cookie", description = "`nr_admin=<token>; HttpOnly; Secure; SameSite=Strict; Path=/; Max-Age=43200`.", schema = @Schema(type = "string"))})
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`INVALID_CREDENTIALS`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/admin/login")
    public ResponseEntity<AdminMeResponse> adminLogin(
            @Valid @RequestBody AdminLoginRequest request) {
        AdminLoginResult result = adminAuthService.adminLogin(request);
        return ResponseEntity.status(200).header(HttpHeaders.SET_COOKIE, result.setCookie()).body(result.admin());
    }

    /**
     * Revokes the admin token and clears the cookie.
     * Operation {@code adminLogout}: {@code POST /admin/logout}.
     */
    @Operation(operationId = "adminLogout", summary = "Revokes the admin token and clears the cookie.", security = {@SecurityRequirement(name = "adminCookie")}, parameters = {@Parameter(name = "X-XSRF-TOKEN", in = ParameterIn.HEADER, required = true, description = "Value of the cookie `XSRF-TOKEN` (double-submit CSRF token).", schema = @Schema(type = "string", minLength = 16, maxLength = 128))})
    @ApiResponse(responseCode = "204", description = "Logged out.")
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/admin/logout")
    public ResponseEntity<Void> adminLogout(
            @Parameter(hidden = true) @AuthenticationPrincipal AdminPrincipal admin) {
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, adminAuthService.adminLogout(admin.adminId())).build();
    }

    /**
     * The authenticated teacher.
     * Operation {@code getAdminMe}: {@code GET /admin/me}.
     */
    @Operation(operationId = "getAdminMe", summary = "The authenticated teacher.", security = {@SecurityRequirement(name = "adminCookie")})
    @ApiResponse(responseCode = "200", description = "Current admin.")
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/admin/me")
    public ResponseEntity<AdminMeResponse> getAdminMe(
            @Parameter(hidden = true) @AuthenticationPrincipal AdminPrincipal admin) {
        return ResponseEntity.status(200).body(adminAuthService.getAdminMe(admin.adminId()));
    }
}
