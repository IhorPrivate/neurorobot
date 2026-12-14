package ua.nure.neurorobot.participants;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.support.SessionFixture;

/** Row I04: two joins with one command id at the same moment create one participant. */
class JoinConcurrencyIT extends AbstractParticipantsIT {

    private static final long WAIT_SECONDS = 30;

    @Test
    @DisplayName("I04 two threads joining with the same commandId at once both answer 201 and leave one participant row")
    void i04_concurrentJoinsWithOneCommandId_createOneParticipant() throws Exception {
        // red when the per-session join lock is removed: both threads insert and the loser fails with 409 or 500
        SessionFixture session = newSession();
        String body = joinBody(UUID.randomUUID(), session.sessionCode(), "Robo", "Bolt");
        csrf();
        CountDownLatch start = new CountDownLatch(1);
        Callable<HttpResponse<String>> joinOnce = () -> {
            start.await();
            return post("/api/v1/join", body, null);
        };
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<HttpResponse<String>> first = pool.submit(joinOnce);
            Future<HttpResponse<String>> second = pool.submit(joinOnce);
            start.countDown();

            List<HttpResponse<String>> answers = List.of(first.get(WAIT_SECONDS, TimeUnit.SECONDS), second.get(WAIT_SECONDS, TimeUnit.SECONDS));

            for (HttpResponse<String> answer : answers) {
                assertThat(answer.statusCode()).as(answer.body()).isEqualTo(201);
            }
            assertThat(joined(answers.get(0)).participantId()).isEqualTo(joined(answers.get(1)).participantId());
            assertThat(participantCount(session.sessionId())).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }
}
