package ua.nure.neurorobot.participants;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Row I16: the infrastructure limits apply to the routes of this module: 10 joins and 5 recoveries per minute and address. */
class RateLimitIT extends AbstractParticipantsIT {

    private HttpResponse<String> joinUnknownSession() throws Exception {
        return post("/api/v1/join", joinBody(UUID.randomUUID(), "ZZZZZZ", "Robo", "Bolt"), null);
    }

    private HttpResponse<String> recoverUnknownSession() throws Exception {
        return post("/api/v1/recover", "{\"sessionCode\":\"ZZZZZZ\",\"recoveryCode\":\"ABCD-EFGH\"}", null);
    }

    @Test
    @DisplayName("I16 the 11th join from one address within a minute answers 429 with Retry-After, and the 6th recovery does too")
    void i16_joinAndRecoverAreRateLimited() throws Exception {
        // red when the limiter watches another join path: the 11th join still answers 404
        for (int i = 1; i <= 10; i++) {
            HttpResponse<String> answer = joinUnknownSession();
            assertThat(answer.statusCode()).as("join " + i + ": " + answer.body()).isEqualTo(404);
        }

        HttpResponse<String> limited = joinUnknownSession();

        assertThat(limited.statusCode()).as(limited.body()).isEqualTo(429);
        assertThat(problemCode(limited)).isEqualTo("RATE_LIMITED");
        assertThat(Integer.parseInt(limited.headers().firstValue("Retry-After").orElseThrow())).isGreaterThanOrEqualTo(1);

        for (int i = 1; i <= 5; i++) {
            HttpResponse<String> answer = recoverUnknownSession();
            assertThat(answer.statusCode()).as("recover " + i + ": " + answer.body()).isEqualTo(401);
        }

        HttpResponse<String> recoverLimited = recoverUnknownSession();

        assertThat(recoverLimited.statusCode()).as(recoverLimited.body()).isEqualTo(429);
        assertThat(recoverLimited.headers().firstValue("Retry-After")).isPresent();
    }
}
