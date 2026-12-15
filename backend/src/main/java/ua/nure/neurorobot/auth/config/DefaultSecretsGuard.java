package ua.nure.neurorobot.auth.config;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.stereotype.Component;
import ua.nure.neurorobot.infra.config.NeurorobotProperties;

/**
 * Stops the start-up when an admin password or recovery pepper committed to the repository is in use while
 * {@code neurorobot.public-base-url} is not a loopback address: the built-in defaults of {@link AuthProperties} and the
 * values of {@code infra/compose/env/backend.env.example}. Local runs, tests and the compose stack on localhost keep
 * them; every other environment must set {@code NEUROROBOT_AUTH_ADMIN_PASSWORD} and
 * {@code NEUROROBOT_AUTH_RECOVERYPEPPER} to values of its own.
 */
@Component
public class DefaultSecretsGuard implements InitializingBean {

    private static final Pattern IPV4_LOOPBACK = Pattern.compile("^127(\\.\\d{1,3}){3}$");

    /** Admin passwords in the repository: the built-in default and the value of {@code backend.env.example}. */
    static final Set<String> COMMITTED_ADMIN_PASSWORDS = Set.of(AuthProperties.DEFAULT_ADMIN_PASSWORD,
            "change-me-local-only");

    /** Recovery peppers in the repository: the built-in default and the value of {@code backend.env.example}. */
    static final Set<String> COMMITTED_RECOVERY_PEPPERS = Set.of(AuthProperties.DEFAULT_RECOVERY_PEPPER,
            "change-me-local-only-32-random-characters");

    private final AuthProperties auth;
    private final NeurorobotProperties platform;

    /**
     * @param auth     auth configuration
     * @param platform platform configuration (public base URL)
     */
    public DefaultSecretsGuard(AuthProperties auth, NeurorobotProperties platform) {
        this.auth = auth;
        this.platform = platform;
    }

    /**
     * Checks the configuration once the bean is created.
     *
     * @throws IllegalStateException a committed secret is in use outside a loopback address; the message names the
     *                               variables to set, never their values
     */
    @Override
    public void afterPropertiesSet() {
        List<String> missing = new ArrayList<>();
        if (COMMITTED_ADMIN_PASSWORDS.contains(auth.admin().password())) {
            missing.add("NEUROROBOT_AUTH_ADMIN_PASSWORD");
        }
        if (COMMITTED_RECOVERY_PEPPERS.contains(auth.recoveryPepper())) {
            missing.add("NEUROROBOT_AUTH_RECOVERYPEPPER");
        }
        if (!missing.isEmpty() && !isLoopback(platform.publicBaseUrl())) {
            throw new IllegalStateException("Secret committed to the repository (built-in default or env example) in use "
                    + "while NEUROROBOT_PUBLIC_BASE_URL is not a localhost address: set " + String.join(" and ", missing));
        }
    }

    /**
     * Whether a URL names this machine: {@code localhost}, a {@code *.localhost} name, {@code 127.x.x.x} or {@code ::1}.
     * An unparsable URL is not loopback.
     *
     * @param url absolute URL
     * @return true for a loopback host
     */
    static boolean isLoopback(String url) {
        String host;
        try {
            host = URI.create(url.trim()).getHost();
        } catch (IllegalArgumentException e) {
            return false;
        }
        if (host == null) {
            return false;
        }
        host = host.toLowerCase(Locale.ROOT);
        if (host.startsWith("[")) {
            // URI keeps the brackets of an IPv6 literal
            host = host.substring(1, host.length() - 1);
        }
        return "localhost".equals(host) || host.endsWith(".localhost") || IPV4_LOOPBACK.matcher(host).matches()
                || "::1".equals(host) || "0:0:0:0:0:0:0:1".equals(host);
    }
}
