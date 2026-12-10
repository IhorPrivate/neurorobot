package ua.nure.neurorobot.participants.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Schema {@code RecoverRequest} of the REST contract.
 *
 * @param sessionCode Join code shown on the projector. Upper-case letters and digits without 0, 1, I, O
 * @param recoveryCode Personal recovery code, shown once after joining
 */
@Schema(description = "Schema `RecoverRequest` of the REST contract.")
public record RecoverRequest(
        @Schema(description = "Join code shown on the projector. Upper-case letters and digits without 0, 1, I, O.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Pattern(regexp = "^[A-HJ-NP-Z2-9]{6}$")
        String sessionCode,
        @Schema(description = "Personal recovery code, shown once after joining.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Pattern(regexp = "^[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}$")
        String recoveryCode) {
}
