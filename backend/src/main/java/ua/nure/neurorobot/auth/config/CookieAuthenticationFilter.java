package ua.nure.neurorobot.auth.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.WebUtils;
import ua.nure.neurorobot.auth.service.NrPrincipal;
import ua.nure.neurorobot.auth.service.Role;
import ua.nure.neurorobot.auth.service.RoleTokenAuthenticator;
import ua.nure.neurorobot.infra.web.ApiPaths;

/**
 * Resolves the cookie of the role a path belongs to through the {@link RoleTokenAuthenticator} beans and sets the
 * principal (architecture section b.2). The role is chosen by path family first, so a browser that holds several
 * cookies is never authenticated with the wrong one: {@code /admin/**} reads {@code nr_admin}, {@code /player/**}
 * reads {@code nr_player}, {@code /screen/**} reads {@code nr_screen} and then {@code nr_admin}, and {@code /ws}
 * reads the cookie named by {@code ?role=}.
 *
 * <p>This is the extension point of the skeleton: it has no authenticator bean of its own, so nobody is
 * authenticated until the owning features add theirs (one bean per role, no file of the skeleton changes).
 */
public class CookieAuthenticationFilter extends OncePerRequestFilter {

    private static final String ADMIN_PREFIX = ApiPaths.V1 + "/admin/";
    private static final String PLAYER_PREFIX = ApiPaths.V1 + "/player/";
    private static final String SCREEN_PREFIX = ApiPaths.V1 + "/screen/";

    private final ObjectProvider<RoleTokenAuthenticator> authenticators;

    /**
     * @param authenticators every {@link RoleTokenAuthenticator} bean of the application, looked up per request
     */
    public CookieAuthenticationFilter(ObjectProvider<RoleTokenAuthenticator> authenticators) {
        this.authenticators = authenticators;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if (SecurityContextHolder.getContext().getAuthentication() == null) {
            Optional<NrPrincipal> principal = resolve(request);
            if (principal.isPresent()) {
                SecurityContext context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(new NrAuthenticationToken(principal.get()));
                SecurityContextHolder.setContext(context);
            }
        }
        filterChain.doFilter(request, response);
    }

    private Optional<NrPrincipal> resolve(HttpServletRequest request) {
        List<RoleTokenAuthenticator> beans = authenticators.orderedStream().toList();
        for (Role role : rolesFor(request)) {
            for (RoleTokenAuthenticator authenticator : beans) {
                if (authenticator.role() != role) {
                    continue;
                }
                Cookie cookie = WebUtils.getCookie(request, authenticator.cookieName());
                if (cookie == null || cookie.getValue() == null || cookie.getValue().isEmpty()) {
                    continue;
                }
                Optional<NrPrincipal> principal = authenticator.authenticate(cookie.getValue());
                if (principal.isPresent()) {
                    return principal;
                }
            }
        }
        return Optional.empty();
    }

    /** Roles whose cookie may authenticate the request, in the order they are tried. */
    static List<Role> rolesFor(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (path.startsWith(ADMIN_PREFIX)) {
            return List.of(Role.ADMIN);
        }
        if (path.startsWith(PLAYER_PREFIX)) {
            return List.of(Role.PARTICIPANT);
        }
        if (path.startsWith(SCREEN_PREFIX)) {
            return List.of(Role.SCREEN, Role.ADMIN);
        }
        if (path.equals(ApiPaths.WEBSOCKET)) {
            String role = request.getParameter("role");
            if ("player".equals(role)) {
                return List.of(Role.PARTICIPANT);
            }
            if ("admin".equals(role)) {
                return List.of(Role.ADMIN);
            }
            if ("screen".equals(role)) {
                return List.of(Role.SCREEN);
            }
        }
        return List.of();
    }
}
