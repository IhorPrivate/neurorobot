package ua.nure.neurorobot.auth.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.infra.config.NeurorobotProperties;

class DefaultSecretsGuardTest {

    private static final String PASSWORD = "deployed-password-1";
    private static final String PEPPER = "deployed-pepper-0123456789abcdef0123";

    private static DefaultSecretsGuard guard(String password, String pepper, String publicBaseUrl) {
        AuthProperties auth = new AuthProperties(new AuthProperties.Admin("teacher", password), Duration.ofHours(12), pepper);
        NeurorobotProperties platform = new NeurorobotProperties(publicBaseUrl,
                new NeurorobotProperties.Docs(false),
                new NeurorobotProperties.Web(true, 65536),
                new NeurorobotProperties.Limits(40, 200, Duration.ofHours(4), Duration.ofMinutes(30), Duration.ofSeconds(45)),
                new NeurorobotProperties.RateLimits(5, 10, 5, 30, 120, 30),
                new NeurorobotProperties.Purge(Duration.ofMinutes(10), Duration.ofHours(24)));
        return new DefaultSecretsGuard(auth, platform);
    }

    // red when: the check is removed, a non-loopback host passes, a loopback host fails, or the message names the
    // wrong variable or carries a secret
    @Test
    void U15_afterPropertiesSet_refusesBuiltInSecretsOutsideLoopback() {
        String defaultPassword = AuthProperties.DEFAULT_ADMIN_PASSWORD;
        String defaultPepper = AuthProperties.DEFAULT_RECOVERY_PEPPER;

        // the defaults on this machine: tests, local runs, the compose stack on localhost
        for (String url : List.of("http://localhost:5173", "http://LOCALHOST:8088/", "http://app.localhost",
                "http://127.0.0.1:8080", "http://127.1.2.3", "http://[::1]:8080", "http://[0:0:0:0:0:0:0:1]")) {
            assertThatCode(() -> guard(defaultPassword, defaultPepper, url).afterPropertiesSet()).as(url).doesNotThrowAnyException();
        }
        // deployed secrets anywhere
        assertThatCode(() -> guard(PASSWORD, PEPPER, "https://neurorobot.example").afterPropertiesSet()).doesNotThrowAnyException();

        // the default password on a public address: names the password variable only
        assertThatThrownBy(() -> guard(defaultPassword, PEPPER, "https://neurorobot.example").afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("NEUROROBOT_AUTH_ADMIN_PASSWORD")
                .hasMessageNotContaining("NEUROROBOT_AUTH_RECOVERYPEPPER")
                .hasMessageNotContaining(defaultPassword);
        // the default pepper on a classroom LAN address: names the pepper variable only
        assertThatThrownBy(() -> guard(PASSWORD, defaultPepper, "http://192.168.1.10:8088").afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("NEUROROBOT_AUTH_RECOVERYPEPPER")
                .hasMessageNotContaining("NEUROROBOT_AUTH_ADMIN_PASSWORD")
                .hasMessageNotContaining(defaultPepper);
        // look-alike hosts and URLs without a host are not loopback
        for (String url : List.of("http://127.example.com", "http://localhost.example.com", "http://10.0.0.1",
                "localhost:5173", "not a url")) {
            assertThatThrownBy(() -> guard(defaultPassword, defaultPepper, url).afterPropertiesSet()).as(url)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("NEUROROBOT_AUTH_ADMIN_PASSWORD and NEUROROBOT_AUTH_RECOVERYPEPPER");
        }
        assertThat(DefaultSecretsGuard.isLoopback("http://localhost")).isTrue();
    }

    // BT-4, red when "change-me-local-only" leaves COMMITTED_ADMIN_PASSWORDS or "change-me-local-only-32-random-characters"
    // leaves COMMITTED_RECOVERY_PEPPERS: the example secret then reaches the LAN or public stack
    @Test
    @DisplayName("BT-4 the committed example secrets of backend.env.example are refused outside localhost and start on localhost")
    void bt4_afterPropertiesSet_refusesExampleSecretsOutsideLoopback() {
        String examplePassword = "change-me-local-only";
        String examplePepper = "change-me-local-only-32-random-characters";

        assertThatThrownBy(() -> guard(examplePassword, PEPPER, "http://192.168.1.10:8088").afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("NEUROROBOT_AUTH_ADMIN_PASSWORD")
                .hasMessageNotContaining("NEUROROBOT_AUTH_RECOVERYPEPPER")
                .hasMessageNotContaining(examplePassword);
        assertThatThrownBy(() -> guard(PASSWORD, examplePepper, "https://neurorobot.example").afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("NEUROROBOT_AUTH_RECOVERYPEPPER")
                .hasMessageNotContaining("NEUROROBOT_AUTH_ADMIN_PASSWORD")
                .hasMessageNotContaining(examplePepper);
        assertThatThrownBy(() -> guard(examplePassword, examplePepper, "https://neurorobot.example").afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("NEUROROBOT_AUTH_ADMIN_PASSWORD and NEUROROBOT_AUTH_RECOVERYPEPPER");
        // the same values on this machine start
        assertThatCode(() -> guard(examplePassword, examplePepper, "http://localhost:8088").afterPropertiesSet())
                .doesNotThrowAnyException();
        // the built-in constants keep their refusal
        assertThatThrownBy(() -> guard(AuthProperties.DEFAULT_ADMIN_PASSWORD, AuthProperties.DEFAULT_RECOVERY_PEPPER,
                "http://192.168.1.10:8088").afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class);
    }
}
