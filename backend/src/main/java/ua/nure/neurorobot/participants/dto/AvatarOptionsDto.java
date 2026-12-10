package ua.nure.neurorobot.participants.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Schema {@code AvatarOptionsDto} of the REST contract.
 *
 * @param bodyColors required
 * @param eyeStyles required
 * @param details required
 */
@Schema(description = "Schema `AvatarOptionsDto` of the REST contract.")
public record AvatarOptionsDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 1, max = 12)
        List<@Size(max = 20) String> bodyColors,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 1, max = 12)
        List<@Size(max = 20) String> eyeStyles,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 1, max = 12)
        List<@Size(max = 20) String> details) {
}
