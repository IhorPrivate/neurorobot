package ua.nure.neurorobot.participants.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Cosmetic only; never an input of scoring or training.
 *
 * @param bodyColor required
 * @param eyeStyle required
 * @param detail required
 */
@Schema(description = "Cosmetic only; never an input of scoring or training.")
public record AvatarDto(
        @Schema(allowableValues = {"SKY", "TEAL", "MINT", "VIOLET", "AMBER", "CORAL"}, requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Pattern(regexp = "^(SKY|TEAL|MINT|VIOLET|AMBER|CORAL)$")
        String bodyColor,
        @Schema(allowableValues = {"ROUND", "OVAL", "VISOR", "PIXEL"}, requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Pattern(regexp = "^(ROUND|OVAL|VISOR|PIXEL)$")
        String eyeStyle,
        @Schema(allowableValues = {"NONE", "ANTENNA", "STRIPES", "BOLTS"}, requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Pattern(regexp = "^(NONE|ANTENNA|STRIPES|BOLTS)$")
        String detail) {
}
