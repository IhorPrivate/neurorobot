package ua.nure.neurorobot.infra.error;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * RFC 9457 problem details with the NeuroRobot extension members. Members that do not apply are left out
 * of the JSON.
 *
 * @param type                {@code urn:neurorobot:problem:<code in kebab-case>}
 * @param title               short name of the problem
 * @param status              HTTP status, 400..599
 * @param detail              human-readable text, safe to show; never contains secrets; may be null
 * @param instance            request path; may be null
 * @param code                machine-readable code
 * @param errors              field errors, present for {@code VALIDATION_FAILED}; otherwise null
 * @param currentStateVersion version the server has now, present for {@code STATE_VERSION_CONFLICT}; otherwise null
 * @param retryAfterSeconds   seconds to wait, present for {@code RATE_LIMITED}; otherwise null
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "RFC 9457 problem details with NeuroRobot extension members.")
public record ProblemDetail(
        @Schema(description = "`urn:neurorobot:problem:<code in kebab-case>`.", format = "uri-reference", requiredMode = Schema.RequiredMode.REQUIRED)
        String type,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 120)
        String title,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "400", maximum = "599")
        Integer status,
        @Schema(description = "Human-readable, safe to show; never contains secrets.", maxLength = 500)
        String detail,
        @Schema(description = "Request path.", format = "uri-reference")
        String instance,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        ProblemCode code,
        @Schema(description = "Field errors, present for `VALIDATION_FAILED`.")
        List<FieldErrorDto> errors,
        @Schema(description = "Present for `STATE_VERSION_CONFLICT` - the version the server has now.", minimum = "0")
        Long currentStateVersion,
        @Schema(description = "Present for `RATE_LIMITED`.", minimum = "1")
        Integer retryAfterSeconds) {
}
