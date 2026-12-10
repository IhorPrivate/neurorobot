package ua.nure.neurorobot.wallet.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;
import java.util.UUID;

/**
 * Schema {@code PurchaseRequest} of the REST contract.
 *
 * @param commandId required
 * @param expectedStateVersion Monotonic version of a mutable state (session or participant)
 * @param upgradeKey required
 * @param params Upgrade-specific parameters; empty for every upgrade of robotics v1; may be null
 */
@Schema(description = "Schema `PurchaseRequest` of the REST contract.")
public record PurchaseRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID commandId,
        @Schema(description = "Monotonic version of a mutable state (session or participant).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long expectedStateVersion,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Pattern(regexp = "^[a-z][a-z0-9._-]{1,79}$")
        String upgradeKey,
        @Schema(description = "Upgrade-specific parameters; empty for every upgrade of robotics v1.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Size(max = 8)
        Map<String, Object> params) {
}
