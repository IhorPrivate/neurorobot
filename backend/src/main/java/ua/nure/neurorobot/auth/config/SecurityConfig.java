package ua.nure.neurorobot.auth.config;

import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.session.NullAuthenticatedSessionStrategy;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import ua.nure.neurorobot.auth.service.RoleTokenAuthenticator;
import ua.nure.neurorobot.infra.config.NeurorobotProperties;
import ua.nure.neurorobot.infra.error.ProblemResponseWriter;
import ua.nure.neurorobot.infra.web.ApiPaths;

/**
 * The security filter chain (architecture section b.2): stateless, no HTTP session, cookie tokens resolved by
 * {@link CookieAuthenticationFilter}, double-submit CSRF (cookie {@code XSRF-TOKEN}, header {@code X-XSRF-TOKEN})
 * on every non-GET request, problem-details answers for 401 and 403.
 *
 * <p>Path rules: {@code /admin/**} needs the admin role (except login), {@code /player/**} the participant role,
 * {@code /screen/{id}/**} the screen or admin role (except access); csrf, join, recover and lookup by code are
 * public. Whether a screen or admin principal belongs to the session of the path is decided by the owning feature.
 */
@Configuration
@EnableWebSecurity
@EnableConfigurationProperties(NeurorobotProperties.class)
public class SecurityConfig {

    /** Name of the CSRF cookie the browser reads. */
    public static final String CSRF_COOKIE = "XSRF-TOKEN";

    /** Name of the header that carries the CSRF token back. */
    public static final String CSRF_HEADER = "X-XSRF-TOKEN";

    /**
     * The one filter chain of the REST API, the actuator and the WebSocket handshake.
     *
     * @param http           builder
     * @param authenticators the {@link RoleTokenAuthenticator} beans features add; none in the skeleton
     * @param problems       writer of 401 and 403 answers
     * @param properties     cookie and documentation settings
     * @return the chain
     * @throws Exception when the chain cannot be built
     */
    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            ObjectProvider<RoleTokenAuthenticator> authenticators,
            ProblemResponseWriter problems,
            NeurorobotProperties properties) throws Exception {
        CookieCsrfTokenRepository csrfTokens = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfTokens.setCookieName(CSRF_COOKIE);
        csrfTokens.setHeaderName(CSRF_HEADER);
        csrfTokens.setCookiePath("/");
        csrfTokens.setCookieCustomizer(cookie -> cookie.secure(properties.web().cookieSecure()).sameSite("Strict"));
        boolean docs = properties.docs().enabled();

        http.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // The STATELESS policy makes SessionManagementFilter run its strategies on every authenticated request
                // (its context repository is a NullSecurityContextRepository); the default CsrfAuthenticationStrategy
                // would then clear the XSRF-TOKEN cookie after each one. The token lives as long as its cookie instead.
                .csrf(csrf -> csrf.csrfTokenRepository(csrfTokens).csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
                        .sessionAuthenticationStrategy(new NullAuthenticatedSessionStrategy()))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(new ProblemAuthenticationEntryPoint(problems))
                        .accessDeniedHandler(new ProblemAccessDeniedHandler(problems)))
                .addFilterBefore(new CookieAuthenticationFilter(authenticators), UsernamePasswordAuthenticationFilter.class)
                .authorizeHttpRequests(requests -> {
                    requests.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll();
                    requests.requestMatchers(HttpMethod.GET, ApiPaths.V1 + "/csrf", ApiPaths.V1 + "/sessions/by-code/*").permitAll();
                    requests.requestMatchers(HttpMethod.POST, ApiPaths.V1 + "/admin/login", ApiPaths.V1 + "/join",
                            ApiPaths.V1 + "/recover", ApiPaths.V1 + "/screen/*/access").permitAll();
                    requests.requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll();
                    if (docs) {
                        requests.requestMatchers(HttpMethod.GET, "/v3/api-docs", "/v3/api-docs.yaml", "/v3/api-docs/**",
                                "/swagger-ui.html", "/swagger-ui/**").permitAll();
                    }
                    requests.requestMatchers(ApiPaths.V1 + "/admin/**").hasRole("ADMIN");
                    requests.requestMatchers(ApiPaths.V1 + "/player/**").hasRole("PARTICIPANT");
                    requests.requestMatchers(ApiPaths.V1 + "/screen/**").hasAnyRole("SCREEN", "ADMIN");
                    requests.requestMatchers(ApiPaths.WEBSOCKET).authenticated();
                    requests.anyRequest().denyAll();
                });
        return http.build();
    }

    /**
     * There is no password or user-details authentication in this application: tokens are checked by the cookie
     * filter. Declaring the manager keeps Spring Boot from creating a default user with a generated password.
     *
     * @return a manager that refuses every request
     */
    @Bean
    AuthenticationManager authenticationManager() {
        return authentication -> {
            throw new AuthenticationServiceException("Password authentication is not available");
        };
    }
}
