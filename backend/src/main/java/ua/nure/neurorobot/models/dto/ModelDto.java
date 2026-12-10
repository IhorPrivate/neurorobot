package ua.nure.neurorobot.models.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.Instant;
import java.util.UUID;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.ai.ModelParameters;

/**
 * One immutable model version (the specification's ModelSnapshot).
 *
 * @param id required
 * @param revision required
 * @param parentModelId The model that was current before this one; null for INITIAL; may be null
 * @param sourceModelId For ROLLBACK - the version whose content was restored; may be null
 * @param stageNo Stage at which the version was created
 * @param origin required
 * @param architecture required
 * @param parameters required
 * @param sha256 Hash of the canonical parameters
 * @param createdAt required
 */
@Schema(description = "One immutable model version (the specification's ModelSnapshot).")
public record ModelDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L)
        Integer revision,
        @Schema(description = "The model that was current before this one; null for INITIAL.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        UUID parentModelId,
        @Schema(description = "For ROLLBACK - the version whose content was restored.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        UUID sourceModelId,
        @Schema(description = "Stage at which the version was created.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(2L)
        Integer stageNo,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        ModelOrigin origin,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        ModelArchitecture architecture,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        ModelParameters parameters,
        @Schema(description = "Hash of the canonical parameters.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Pattern(regexp = "^[0-9a-f]{64}$")
        String sha256,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Instant createdAt) {
}
