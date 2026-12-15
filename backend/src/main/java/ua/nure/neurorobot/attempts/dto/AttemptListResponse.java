package ua.nure.neurorobot.attempts.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Schema {@code AttemptListResponse} of the REST contract.
 *
 * @param items required
 */
@Schema(description = "Schema `AttemptListResponse` of the REST contract.")
public record AttemptListResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 6)
        List<@Valid AttemptDto> items) {
}
