package ua.nure.neurorobot.infra.error;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One rejected field of a request.
 *
 * @param field   JSON path of the field, for example {@code changes[2].value}
 * @param message human-readable reason, safe to show
 */
@Schema(description = "One rejected field of a request, present for `VALIDATION_FAILED`.")
public record FieldErrorDto(
        @Schema(description = "JSON path of the field, for example `changes[2].value`.", requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 120)
        String field,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 200)
        String message) {
}
