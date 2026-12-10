package ua.nure.neurorobot.auth.config;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.stereotype.Component;
import ua.nure.neurorobot.infra.config.NeurorobotProperties;

/**
 * Stops the start-up when the built-in admin password or recovery pepper of {@link AuthProperties} is in use while
 * {@code neurorobot.public-base-url} is not a loopback address. Local runs and tests keep the defaults; every other
 * environment must set {@code NEUROROBOT_AUTH_ADMIN_PASSWORD} and {@code NEUROROBOT_AUTH_RECOVERYPEPPER}.
 */
@Component
public class DefaultSecretsGuard implements InitializingBean {

    private static final Pattern IPV4_LOOPBACK = Pattern.compile("^127(\\.\\d{1,3}){3}$");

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
     * @throws IllegalStateException a built-in secret is in use outside a loopback address; the message names the
     *                               variables to set, never their values
     */
    @Override
    public void afterPropertiesSet() {
        List<String> missing = new ArrayList<>();
        if (AuthProperties.DEFAULT_ADMIN_PASSWORD.equals(auth.admin().password())) {
            missing.add("NEUROROBOT_AUTH_ADMIN_PASSWORD");
        }
        if (AuthProperties.DEFAULT_RECOVERY_PEPPER.equals(auth.recoveryPepper())) {
            missing.add("NEUROROBOT_AUTH_RECOVERYPEPPER");
        }
        if (!missing.isEmpty() && !isLoopback(platform.publicBaseUrl())) {
            throw new IllegalStateException("Built-in local secret in use while NEUROROBOT_PUBLIC_BASE_URL is not a "
                    + "localhost address: set " + String.join(" and ", missing));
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
