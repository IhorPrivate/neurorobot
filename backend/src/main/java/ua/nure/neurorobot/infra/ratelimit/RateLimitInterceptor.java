package ua.nure.neurorobot.infra.ratelimit;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.security.Principal;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import ua.nure.neurorobot.infra.config.NeurorobotProperties;
import ua.nure.neurorobot.infra.error.RateLimitedException;
import ua.nure.neurorobot.infra.web.ApiPaths;

/**
 * Applies the rate limits of architecture section b.6 to REST requests: the public entry routes per client
 * address, every authenticated principal, and player commands per participant. A refused request ends as
 * 429 {@code RATE_LIMITED} with {@code Retry-After}. Routes are recognised by the pattern of the matched handler
 * mapping, the form Spring MVC and the security rules decide on, so an encoded spelling of a path
 * ({@code /api/v1/admin/logi%6E}) falls into the same bucket as the plain one.
 */
public class RateLimitInterceptor implements HandlerInterceptor {

    private static final String LOGIN = ApiPaths.V1 + "/admin/login";
    private static final String JOIN = ApiPaths.V1 + "/join";
    private static final String RECOVER = ApiPaths.V1 + "/recover";
    private static final String LOOKUP_PREFIX = ApiPaths.V1 + "/sessions/by-code/";
    private static final String PLAYER_PREFIX = ApiPaths.V1 + "/player/";
    private static final String HEARTBEAT = ApiPaths.V1 + "/player/heartbeat";

    private final TokenBucketRateLimiter limiter;
    private final NeurorobotProperties.RateLimits limits;

    /**
     * @param limiter the buckets
     * @param limits  permits per minute
     */
    public RateLimitInterceptor(TokenBucketRateLimiter limiter, NeurorobotProperties.RateLimits limits) {
        this.limiter = limiter;
        this.limits = limits;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String path = routeOf(request);
        String method = request.getMethod();
        String address = request.getRemoteAddr();
        if ("POST".equals(method) && LOGIN.equals(path)) {
            acquire("login:" + address, limits.loginPerMinute());
        } else if ("POST".equals(method) && JOIN.equals(path)) {
            acquire("join:" + address, limits.joinPerMinute());
        } else if ("POST".equals(method) && RECOVER.equals(path)) {
            acquire("recover:" + address, limits.recoverPerMinute());
        } else if ("GET".equals(method) && path.startsWith(LOOKUP_PREFIX)) {
            acquire("lookup:" + address, limits.lookupPerMinute());
        }
        Principal principal = request.getUserPrincipal();
        if (principal != null) {
            acquire("principal:" + principal.getName(), limits.authenticatedPerMinute());
            if (isPlayerCommand(method, path)) {
                acquire("player-command:" + principal.getName(), limits.playerMutationsPerMinute());
            }
        }
        return true;
    }

    /**
     * The matched mapping pattern, for example {@code /api/v1/sessions/by-code/{code}}; the raw path when no
     * mapping exposed one.
     */
    private static String routeOf(HttpServletRequest request) {
        if (request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE) instanceof String pattern) {
            return pattern;
        }
        return request.getRequestURI().substring(request.getContextPath().length());
    }

    private static boolean isPlayerCommand(String method, String path) {
        boolean mutation = "POST".equals(method) || "PUT".equals(method) || "PATCH".equals(method) || "DELETE".equals(method);
        return mutation && path.startsWith(PLAYER_PREFIX) && !HEARTBEAT.equals(path);
    }

    private void acquire(String key, int permitsPerMinute) {
        int retryAfter = limiter.tryAcquire(key, permitsPerMinute);
        if (retryAfter > 0) {
            throw new RateLimitedException(retryAfter);
        }
    }
}
