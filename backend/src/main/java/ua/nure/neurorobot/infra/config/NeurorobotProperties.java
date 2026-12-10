package ua.nure.neurorobot.infra.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Platform configuration {@code neurorobot.*} (architecture section b.6). Values come from environment variables
 * through {@code application.yaml}; a wrong value stops the start-up. Feature modules add their own
 * {@code @ConfigurationProperties("neurorobot.<module>")} records and do not extend this one.
 *
 * @param publicBaseUrl address the browser uses, for example {@code https://neurorobot.example}; base of the join
 *                      and screen URLs and the only accepted WebSocket origin
 * @param docs          OpenAPI document and Swagger UI
 * @param web           cookie and request limits
 * @param limits        platform limits that are not per world
 * @param rateLimits    requests per minute of the in-memory token buckets
 * @param purge         scheduled removal of expired sessions
 */
@ConfigurationProperties(prefix = "neurorobot")
@Validated
public record NeurorobotProperties(
        @NotBlank String publicBaseUrl,
        @NotNull @Valid Docs docs,
        @NotNull @Valid Web web,
        @NotNull @Valid Limits limits,
        @NotNull @Valid RateLimits rateLimits,
        @NotNull @Valid Purge purge) {

    /**
     * OpenAPI document and Swagger UI.
     *
     * @param enabled true: {@code /v3/api-docs} and {@code /swagger-ui.html} are served; off in production
     */
    public record Docs(boolean enabled) {
    }

    /**
     * Cookie and request limits.
     *
     * @param cookieSecure    Secure attribute of every cookie the application sets
     * @param maxRequestBytes largest accepted request body in bytes
     */
    public record Web(boolean cookieSecure, @Min(1024) long maxRequestBytes) {
    }

    /**
     * Platform limits.
     *
     * @param maxParticipants  participants per session
     * @param maxModelVersions model versions per participant
     * @param sessionLifetime  lifetime of a session from its creation
     * @param lessonBudget     lesson time shown to the teacher
     * @param presenceTimeout  a participant without heartbeat or socket for this long is offline
     */
    public record Limits(
            @Min(1) int maxParticipants,
            @Min(1) int maxModelVersions,
            @NotNull Duration sessionLifetime,
            @NotNull Duration lessonBudget,
            @NotNull Duration presenceTimeout) {
    }

    /**
     * Requests per minute.
     *
     * @param loginPerMinute           admin login, per client address
     * @param joinPerMinute            join, per client address
     * @param recoverPerMinute         recovery, per client address
     * @param lookupPerMinute          lookup by code, per client address
     * @param authenticatedPerMinute   any request of an authenticated principal
     * @param playerMutationsPerMinute player commands, per participant
     */
    public record RateLimits(
            @Min(1) int loginPerMinute,
            @Min(1) int joinPerMinute,
            @Min(1) int recoverPerMinute,
            @Min(1) int lookupPerMinute,
            @Min(1) int authenticatedPerMinute,
            @Min(1) int playerMutationsPerMinute) {
    }

    /**
     * Scheduled removal of expired sessions.
     *
     * @param interval  pause between two runs
     * @param retention how long a session is kept after {@code expires_at}
     */
    public record Purge(@NotNull Duration interval, @NotNull Duration retention) {
    }
}
