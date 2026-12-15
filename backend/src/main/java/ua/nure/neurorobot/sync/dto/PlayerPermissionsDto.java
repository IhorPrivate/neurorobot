package ua.nure.neurorobot.sync.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * Results of the session state machine guards for this participant right now; the client only mirrors them.
 *
 * @param canEditArchitecture required
 * @param canEditWeights required
 * @param canTrain required
 * @param canBuy required
 * @param canStartAttempt required
 */
@Schema(description = "Results of the session state machine guards for this participant right now; the client only mirrors them.")
public record PlayerPermissionsDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        PermissionDto canEditArchitecture,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        PermissionDto canEditWeights,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        PermissionDto canTrain,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        PermissionDto canBuy,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        PermissionDto canStartAttempt) {
}
