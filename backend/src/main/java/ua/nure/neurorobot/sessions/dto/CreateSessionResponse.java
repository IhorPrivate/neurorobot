package ua.nure.neurorobot.sessions.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Schema {@code CreateSessionResponse} of the REST contract.
 *
 * @param session required
 * @param joinUrl {@code &lt;public base URL&gt;/player/join?code=&lt;code&gt;}; the QR code is drawn from it in the browser
 * @param screenUrl {@code &lt;public base URL&gt;/screen/&lt;sessionId&gt;#token=&lt;screenToken&gt;}
 * @param screenToken required
 */
@Schema(description = "Schema `CreateSessionResponse` of the REST contract.")
public record CreateSessionResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        SessionSnapshot session,
        @Schema(description = "`<public base URL>/player/join?code=<code>`; the QR code is drawn from it in the browser.", format = "uri", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        String joinUrl,
        @Schema(description = "`<public base URL>/screen/<sessionId>#token=<screenToken>`.", format = "uri", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        String screenUrl,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 32, max = 128)
        String screenToken) {
}
