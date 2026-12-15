package ua.nure.neurorobot.participants;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.support.SessionFixture;

/**
 * Rows BT-1 to BT-3 (they replace I16): with the default configuration (no rate property overridden) a class of 30
 * behind one address can join, recover and look the session up, and the three routes are still limited. The limiter
 * uses the real clock and a bucket refills N permits a minute, so a permit comes back every 60/N seconds: the first
 * 429 comes at request N + 1, or at most {@code floor(elapsedSeconds * N / 60)} requests later.
 */
class RateLimitIT extends AbstractParticipantsIT {

    /** Defaults of {@code application.yaml}: join, recover and lookup per minute and address. */
    private static final int JOIN_LIMIT = 40;
    private static final int RECOVER_LIMIT = 40;
    private static final int LOOKUP_LIMIT = 90;

    @FunctionalInterface
    private interface Call {
        HttpResponse<String> send() throws Exception;
    }

    private HttpResponse<String> joinUnknownSession() throws Exception {
        return post("/api/v1/join", joinBody(UUID.randomUUID(), "ZZZZZZ", "Robo", "Bolt"), null);
    }

    private HttpResponse<String> recoverUnknownSession() throws Exception {
        return post("/api/v1/recover", "{\"sessionCode\":\"ZZZZZZ\",\"recoveryCode\":\"ABCD-EFGH\"}", null);
    }

    /**
     * Sends requests one after another, numbered from {@code sent + 1}, until the first 429. Every earlier answer must
     * have status {@code okStatus}; the 429 must come at request {@code limit + 1} or, because of the refill since
     * {@code startNanos}, at most {@code floor(elapsedSeconds * limit / 60)} requests later.
     */
    private static void assertFirstRefusalNear(int limit, int sent, long startNanos, int okStatus, Call call) throws Exception {
        for (int n = sent + 1; n <= 3 * limit; n++) {
            HttpResponse<String> answer = call.send();
            if (answer.statusCode() == 429) {
                double elapsedSeconds = (System.nanoTime() - startNanos) / 1e9;
                long latest = limit + 1 + (long) Math.floor(elapsedSeconds * limit / 60.0);
                assertThat((long) n).as("request of the first 429, after %.1f s".formatted(elapsedSeconds))
                        .isBetween((long) limit + 1, latest);
                assertThat(problemCode(answer)).isEqualTo("RATE_LIMITED");
                assertThat(Integer.parseInt(answer.headers().firstValue("Retry-After").orElseThrow())).isGreaterThanOrEqualTo(1);
                return;
            }
            assertThat(answer.statusCode()).as("request " + n + ": " + answer.body()).isEqualTo(okStatus);
        }
        throw new AssertionError("no 429 within " + 3 * limit + " requests");
    }

    @Test
    @DisplayName("BT-1 30 pupils behind one address join under the default limits; unknown-code joins then answer 404 up to the 40th and the first 429 comes at the 41st")
    void bt1_thirtyJoinsFromOneAddressPass_joinIsStillLimited() throws Exception {
        // red when the join default is 10 again (the 11th join answers 429) or when the join branch of the interceptor is gone (no 429)
        SessionFixture session = newSession();
        long start = System.nanoTime();

        for (int i = 1; i <= 30; i++) {
            join(session, "Pupil %02d".formatted(i));
        }

        assertFirstRefusalNear(JOIN_LIMIT, 30, start, 404, this::joinUnknownSession);
    }

    @Test
    @DisplayName("BT-2 40 recoveries with a wrong code from one address answer 401, then the first 429 with Retry-After")
    void bt2_fortyRecoveriesFromOneAddressPass_recoverIsStillLimited() throws Exception {
        // red when the recover default is 5 again (the 6th recovery answers 429) or when the recover branch is gone (no 429)
        long start = System.nanoTime();

        assertFirstRefusalNear(RECOVER_LIMIT, 0, start, 401, this::recoverUnknownSession);
    }

    @Test
    @DisplayName("BT-3 90 lookups of an existing session from one address answer 200, then the first 429")
    void bt3_ninetyLookupsFromOneAddressPass_lookupIsStillLimited() throws Exception {
        // red when the lookup default is 30 again (the 31st lookup answers 429) or when the lookup branch is gone (no 429)
        SessionFixture session = newSession();
        long start = System.nanoTime();

        assertFirstRefusalNear(LOOKUP_LIMIT, 0, start, 200,
                () -> sendFrom(address, "GET", "/api/v1/sessions/by-code/" + session.sessionCode(), null, null, false));
    }
}
