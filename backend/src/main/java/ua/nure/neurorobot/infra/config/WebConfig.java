package ua.nure.neurorobot.infra.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import ua.nure.neurorobot.infra.error.ProblemResponseWriter;
import ua.nure.neurorobot.infra.ratelimit.RateLimitInterceptor;
import ua.nure.neurorobot.infra.ratelimit.TokenBucketRateLimiter;
import ua.nure.neurorobot.infra.web.ApiPaths;
import ua.nure.neurorobot.infra.web.RequestSizeLimitFilter;

/**
 * Cross-cutting web beans: the rate limiter in front of every REST route and the request size limit in front of
 * the whole filter chain.
 */
@Configuration
public class WebConfig {

    /**
     * The token buckets of the application.
     *
     * @param clock the application clock
     * @return the limiter
     */
    @Bean
    TokenBucketRateLimiter rateLimiter(Clock clock) {
        return new TokenBucketRateLimiter(clock);
    }

    /**
     * Registers the rate limit interceptor for {@code /api/v1/**}.
     *
     * @param limiter    the buckets
     * @param properties permits per minute
     * @return the MVC configurer
     */
    @Bean
    WebMvcConfigurer rateLimitConfigurer(TokenBucketRateLimiter limiter, NeurorobotProperties properties) {
        RateLimitInterceptor interceptor = new RateLimitInterceptor(limiter, properties.rateLimits());
        return new WebMvcConfigurer() {
            @Override
            public void addInterceptors(InterceptorRegistry registry) {
                registry.addInterceptor(interceptor).addPathPatterns(ApiPaths.V1 + "/**");
            }
        };
    }

    /**
     * The request size limit; runs before the security filter chain.
     *
     * @param properties the limit
     * @param problems   writer of the error answer
     * @return the servlet filter, registered for every path
     */
    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE + 10)
    RequestSizeLimitFilter requestSizeLimitFilter(NeurorobotProperties properties, ProblemResponseWriter problems) {
        return new RequestSizeLimitFilter(properties.web().maxRequestBytes(), problems);
    }
}
