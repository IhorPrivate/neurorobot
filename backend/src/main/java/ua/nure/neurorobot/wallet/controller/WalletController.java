package ua.nure.neurorobot.wallet.controller;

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
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ua.nure.neurorobot.auth.service.ParticipantPrincipal;
import ua.nure.neurorobot.infra.error.ProblemDetail;
import ua.nure.neurorobot.infra.web.ApiPaths;
import ua.nure.neurorobot.participants.service.CommandOutcome;
import ua.nure.neurorobot.wallet.dto.PurchaseRequest;
import ua.nure.neurorobot.wallet.dto.PurchaseResponse;
import ua.nure.neurorobot.wallet.dto.ShopCatalogueResponse;
import ua.nure.neurorobot.wallet.dto.WalletHistoryResponse;
import ua.nure.neurorobot.wallet.service.ShopService;

/**
 * Currency ledger and shop of a participant. HTTP only: binds and validates the request, reads the principal, calls one
 * service method and returns its DTO (architecture section b.1).
 */
@RestController
@RequestMapping(ApiPaths.V1)
@Tag(name = "Wallet", description = "Module `wallet`. Currency ledger and shop.")
public class WalletController {

    private static final String IDEMPOTENT_REPLAY = "Idempotent-Replay";

    private final ShopService shopService;

    /**
     * @param shopService service of this module the routes delegate to
     */
    public WalletController(ShopService shopService) {
        this.shopService = shopService;
    }

    /**
     * Shop catalogue of the session's world with prices, and what this participant may buy now.
     * Operation {@code getShopCatalogue}: {@code GET /player/shop}.
     */
    @Operation(operationId = "getShopCatalogue", summary = "Shop catalogue of the session's world with prices, and what this participant may buy now.", security = {@SecurityRequirement(name = "participantCookie")})
    @ApiResponse(responseCode = "200", description = "Catalogue.")
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/player/shop")
    public ResponseEntity<ShopCatalogueResponse> getShopCatalogue(
            @Parameter(hidden = true) @AuthenticationPrincipal ParticipantPrincipal participant) {
        return ResponseEntity.status(200).body(shopService.getShopCatalogue(participant.participantId()));
    }

    /**
     * Buys an upgrade of kind SENSOR. Training packs are bought through `startTraining`.
     * Operation {@code purchaseUpgrade}: {@code POST /player/upgrades}.
     */
    @Operation(operationId = "purchaseUpgrade", summary = "Buys an upgrade of kind SENSOR. Training packs are bought through `startTraining`.", description = "A sensor extends the input layer; the new input weights start at 0, so behaviour is unchanged until the model is trained or edited. The result is a new model version (UPGRADE).", security = {@SecurityRequirement(name = "participantCookie")}, parameters = {@Parameter(name = "X-XSRF-TOKEN", in = ParameterIn.HEADER, required = true, description = "Value of the cookie `XSRF-TOKEN` (double-submit CSRF token).", schema = @Schema(type = "string", minLength = 16, maxLength = 128))})
    @ApiResponse(responseCode = "200", description = "Bought and applied.")
    @ApiResponse(responseCode = "400", description = "`VALIDATION_FAILED` (with `errors`) or `MALFORMED_REQUEST`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "`STATE_VERSION_CONFLICT` (with `currentStateVersion`), `COMMAND_ID_REUSED`, or a guard of the session state machine - `SESSION_NOT_ACTIVE`, `SESSION_PAUSED`, `SESSION_FINISHED`, `STAGE_NOT_OPEN`, `ATTEMPT_RUNNING`, `TRAINING_ACTIVE`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "422", description = "`INSUFFICIENT_BALANCE`, `UPGRADE_NOT_AVAILABLE` (unknown key, wrong stage or a training pack) or `UPGRADE_ALREADY_OWNED`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping("/player/upgrades")
    public ResponseEntity<PurchaseResponse> purchaseUpgrade(
            @Parameter(hidden = true) @AuthenticationPrincipal ParticipantPrincipal participant,
            @Valid @RequestBody PurchaseRequest request) {
        return respond(shopService.purchaseUpgrade(participant.participantId(), request));
    }

    /**
     * Balance and the immutable list of grants and spends, newest first.
     * Operation {@code getWalletHistory}: {@code GET /player/wallet/transactions}.
     */
    @Operation(operationId = "getWalletHistory", summary = "Balance and the immutable list of grants and spends, newest first.", security = {@SecurityRequirement(name = "participantCookie")})
    @ApiResponse(responseCode = "200", description = "Wallet history.")
    @ApiResponse(responseCode = "401", description = "`UNAUTHENTICATED` - the cookie is missing, expired or revoked.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "`FORBIDDEN` (wrong role, a session of another admin, another session) or `CSRF_INVALID`.", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "429", description = "`RATE_LIMITED`.", headers = {@Header(name = "Retry-After", description = "Seconds to wait.", schema = @Schema(type = "integer"))}, content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/player/wallet/transactions")
    public ResponseEntity<WalletHistoryResponse> getWalletHistory(
            @Parameter(hidden = true) @AuthenticationPrincipal ParticipantPrincipal participant) {
        return ResponseEntity.status(200).body(shopService.getWalletHistory(participant.participantId()));
    }

    private static <R> ResponseEntity<R> respond(CommandOutcome<R> outcome) {
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(outcome.status());
        if (outcome.replayed()) {
            builder.header(IDEMPOTENT_REPLAY, "true");
        }
        return builder.body(outcome.body());
    }
}
