package ua.nure.neurorobot.participants;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;
import ua.nure.neurorobot.events.api.SessionCancelled;
import ua.nure.neurorobot.support.SessionFixture;

/** Rows I06 and I07: recovery rotates the cookie without a code oracle, and a cancelled session revokes every cookie. */
class RecoveryIT extends AbstractParticipantsIT {

    private static String recoverBody(String sessionCode, String recoveryCode) {
        return "{\"sessionCode\":\"" + sessionCode + "\",\"recoveryCode\":\"" + recoveryCode + "\"}";
    }

    @Test
    @DisplayName("I06 recovery with the right code answers 200 and a new cookie, the old cookie answers 401; a wrong code and an unknown session answer the same 401 RECOVERY_FAILED")
    void i06_recoverRotatesTheCookie_withoutACodeOracle() throws Exception {
        // red when the old token is not revoked: the old cookie keeps answering 200
        SessionFixture session = newSession();
        Joined joined = join(session, "Robo");

        HttpResponse<String> recovered = post("/api/v1/recover", recoverBody(session.sessionCode(), joined.recoveryCode()), null);

        assertThat(recovered.statusCode()).as(recovered.body()).isEqualTo(200);
        assertThat(map(recovered.body()).get("participantId")).isEqualTo(joined.participantId().toString());
        assertThat(map(recovered.body()).get("stateVersion")).isEqualTo(0);
        String fresh = playerToken(recovered);
        assertThat(fresh).isNotEqualTo(joined.token());
        assertThat(heartbeat(fresh).statusCode()).isEqualTo(200);
        assertThat(heartbeat(joined.token()).statusCode()).isEqualTo(401);
        assertThat(journalRows(joined.participantId(), "participant_reconnected")).isEqualTo(1);

        String wrongCode = joined.recoveryCode().startsWith("A") ? "BBBB-CCCC" : "AAAA-CCCC";
        HttpResponse<String> wrong = post("/api/v1/recover", recoverBody(session.sessionCode(), wrongCode), null);
        HttpResponse<String> unknown = post("/api/v1/recover", recoverBody("ZZZZZZ", joined.recoveryCode()), null);

        assertThat(wrong.statusCode()).as(wrong.body()).isEqualTo(401);
        assertThat(unknown.statusCode()).as(unknown.body()).isEqualTo(401);
        assertThat(problemCode(wrong)).isEqualTo("RECOVERY_FAILED");
        assertThat(unknown.body()).isEqualTo(wrong.body());
        assertThat(heartbeat(fresh).statusCode()).isEqualTo(200);
    }

    @Test
    @DisplayName("I07 a committed SessionCancelled revokes the cookie and the recovery code of every participant")
    void i07_cancelRevokesCredentials() throws Exception {
        // red when the revoker is not a bean: the cookie and the recovery code keep working
        SessionFixture session = newSession();
        Joined joined = join(session, "Robo");
        assertThat(heartbeat(joined.token()).statusCode()).isEqualTo(200);

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> eventPublisher.publishEvent(
                new SessionCancelled(session.sessionId(), session.adminId(), 5L, 0, Instant.now())));

        assertThat(heartbeat(joined.token()).statusCode()).isEqualTo(401);
        HttpResponse<String> recover = post("/api/v1/recover", recoverBody(session.sessionCode(), joined.recoveryCode()), null);
        assertThat(recover.statusCode()).as(recover.body()).isEqualTo(401);
        assertThat(problemCode(recover)).isEqualTo("RECOVERY_FAILED");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM participant_credentials WHERE session_id = ? AND revoked_at IS NULL",
                Integer.class, session.sessionId())).isEqualTo(0);
    }

    @Test
    @DisplayName("I20 two recoveries of one code at the same time answer 200 or 401 RECOVERY_FAILED, never 500; one active credential remains and exactly one cookie works")
    void i20_concurrentRecovery_neverAnswers500() throws Exception {
        // red when participants.flush() is dropped in recoverParticipant: the loser fails at commit with 500
        SessionFixture session = newSession();
        Joined joined = join(session, "Robo");
        csrf();
        String body = recoverBody(session.sessionCode(), joined.recoveryCode());
        String first = address.replaceFirst("^10\\.7\\.", "10.8.");
        String second = address.replaceFirst("^10\\.7\\.", "10.9.");
        java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Callable<HttpResponse<String>> a = () -> {
                go.await();
                return sendFrom(first, "POST", "/api/v1/recover", body, null, true);
            };
            java.util.concurrent.Callable<HttpResponse<String>> b = () -> {
                go.await();
                return sendFrom(second, "POST", "/api/v1/recover", body, null, true);
            };
            java.util.concurrent.Future<HttpResponse<String>> one = pool.submit(a);
            java.util.concurrent.Future<HttpResponse<String>> two = pool.submit(b);
            go.countDown();
            java.util.List<HttpResponse<String>> answers = java.util.List.of(
                    one.get(30, java.util.concurrent.TimeUnit.SECONDS), two.get(30, java.util.concurrent.TimeUnit.SECONDS));

            int working = 0;
            int succeeded = 0;
            for (HttpResponse<String> answer : answers) {
                assertThat(answer.statusCode()).as(answer.body()).isIn(200, 401);
                if (answer.statusCode() == 401) {
                    assertThat(problemCode(answer)).isEqualTo("RECOVERY_FAILED");
                } else {
                    succeeded++;
                    if (heartbeat(playerToken(answer)).statusCode() == 200) {
                        working++;
                    }
                }
            }
            assertThat(succeeded).isGreaterThanOrEqualTo(1);
            assertThat(working).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM participant_credentials WHERE participant_id = ? AND revoked_at IS NULL",
                Integer.class, joined.participantId())).isEqualTo(1);
        assertThat(heartbeat(joined.token()).statusCode()).isEqualTo(401);
    }
}
