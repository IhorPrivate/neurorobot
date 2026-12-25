package ua.nure.neurorobot.attempts.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Schema {@code AttemptListResponse} of the REST contract.
 *
 * @param items The scored attempts asked for, by stage and attempt number. At most 15 - three attempts per level, up
 *              to five levels
 */
@Schema(description = "Schema `AttemptListResponse` of the REST contract.")
public record AttemptListResponse(
        @Schema(description = "The scored attempts asked for, by stage and attempt number. At most 15 - three attempts per level, up to five levels.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 15)
        List<@Valid AttemptDto> items) {
}
