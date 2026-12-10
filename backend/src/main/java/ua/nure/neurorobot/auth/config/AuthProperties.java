package ua.nure.neurorobot.auth.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration {@code neurorobot.auth.*} of the auth module. The defaults are for local use only; deployments
 * set {@code NEUROROBOT_AUTH_ADMIN_USERNAME}, {@code NEUROROBOT_AUTH_ADMIN_PASSWORD} and
 * {@code NEUROROBOT_AUTH_RECOVERYPEPPER}.
 *
 * @param admin           the single teacher account created at start-up
 * @param adminSessionTtl lifetime of an admin token
 * @param recoveryPepper  secret key of the recovery-code hash
 */
@Validated
@ConfigurationProperties("neurorobot.auth")
public record AuthProperties(
        @NotNull @Valid @DefaultValue Admin admin,
        @NotNull @DefaultValue("PT12H") Duration adminSessionTtl,
        @NotBlank @Size(min = 32) @DefaultValue("local-dev-pepper-0123456789abcdef0123") String recoveryPepper) {

    /**
     * The teacher account.
     *
     * @param username user name, 3 to 80 characters
     * @param password clear password from configuration, 8 to 200 characters
     */
    public record Admin(
            @NotBlank @Size(min = 3, max = 80) @DefaultValue("teacher") String username,
            @NotBlank @Size(min = 8, max = 200) @DefaultValue("local-dev-password") String password) {
    }
}
