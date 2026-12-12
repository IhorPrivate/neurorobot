package ua.nure.neurorobot.sessions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import ua.nure.neurorobot.auth.service.SessionAccessResolver;
import ua.nure.neurorobot.auth.service.TokenService;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.realtime.service.SessionVersionSource;
import ua.nure.neurorobot.sessions.dto.SessionSnapshot;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionState;
import ua.nure.neurorobot.sessions.service.SessionTiming;
import ua.nure.neurorobot.sessions.service.SessionWorld;

/** Rows I20 and I21: the read ports other modules use, against the database. */
class SessionQueryIT extends SessionItSupport {

    @Autowired
    private SessionQuery query;

    @Autowired
    private SessionAccessResolver resolver;

    @Autowired
    private SessionVersionSource versions;

    @Autowired
    private TokenService tokens;

    @Autowired
    private PlatformTransactionManager transactionManager;

    // red when: findForShare takes no row lock (the pause is not held back by a player command that holds the session)
    @Test
    void I20_lockForPlayerCommand_aConcurrentPauseWaitsUntilTheHolderCommits() throws Exception {
        Created session = newSession();
        run(session.id(), "start", 0);
        ExecutorService pool = Executors.newFixedThreadPool(1);
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try {
            Future<?> holder = pool.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                query.lockForPlayerCommand(session.id());
                locked.countDown();
                try {
                    assertThat(release.await(WAIT, TimeUnit.SECONDS)).as("released in time").isTrue();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
            }));
            assertThat(locked.await(WAIT, TimeUnit.SECONDS)).isTrue();

            CompletableFuture<HttpResponse<String>> pausing = adminPostAsync(admin, SESSIONS + "/" + session.id() + "/pause",
                    pauseBody(UUID.randomUUID(), 1, null));

            assertThatThrownBy(() -> pausing.get(1, TimeUnit.SECONDS)).as("the pause waits for the lock").isInstanceOf(TimeoutException.class);
            assertThat(versionInDb(session.id())).isEqualTo(1L);

            release.countDown();
            holder.get(WAIT, TimeUnit.SECONDS);
            HttpResponse<String> answer = pausing.get(WAIT, TimeUnit.SECONDS);
            assertThat(answer.statusCode()).as(answer.body()).isEqualTo(200);
            assertThat(versionInDb(session.id())).isEqualTo(2L);
        } finally {
            release.countDown();
            pool.shutdownNow();
            assertThat(pool.awaitTermination(WAIT, TimeUnit.SECONDS)).isTrue();
        }
    }

    // red when: findByCode filters by status (a cancelled session is not found), one of the ports answers from the wrong
    // column, or an unknown id is not reported
    @Test
    void I21_queryPorts_findByCodeStateTimingWorldScreenTokenExpiryAndOwnership() throws Exception {
        Created session = newSession();
        Admin other = newAdmin();

        assertThat(query.findByCode(session.code())).map(SessionSnapshot::status).contains(SessionStatus.LOBBY);
        ok(command(admin, session.id(), "cancel", 0));

        assertThat(query.findByCode(session.code())).as("any status").map(SessionSnapshot::status).contains(SessionStatus.CANCELLED);
        assertThat(query.findByCode("000000")).isEmpty();
        assertThat(query.snapshot(session.id()).version()).isEqualTo(1L);
        assertThat(query.state(session.id())).isEqualTo(new SessionState(SessionStatus.CANCELLED, 0, false, 1L));
        SessionTiming timing = query.timing(session.id());
        assertThat(timing.startedAt()).isNull();
        assertThat(timing.endedAt()).isNotNull();
        assertThat(timing.paused()).isFalse();
        assertThat(timing.pauseStartedAt()).isNull();
        assertThat(timing.pauseTotalMs()).isZero();
        long seed = jdbc.queryForObject("SELECT session_seed FROM game_sessions WHERE id = ?", Long.class, session.id());
        assertThat(query.world(session.id())).isEqualTo(new SessionWorld("robotics", "1.0.0", seed));
        assertThat(query.joinUrl("ABC234")).endsWith("/player/join?code=ABC234");

        assertThat(resolver.sessionIdForScreenToken(tokens.hash(session.screenToken()))).contains(session.id());
        assertThat(resolver.sessionIdForScreenToken(tokens.hash("not-a-screen-token"))).isEmpty();
        assertThat(resolver.sessionExpiresAt(session.id())).get().satisfies(expiresAt -> assertThat(expiresAt).isAfter(Instant.now()));
        assertThat(resolver.sessionExpiresAt(UUID.randomUUID())).isEmpty();
        assertThat(resolver.isAdminOfSession(admin.id(), session.id())).isTrue();
        assertThat(resolver.isAdminOfSession(other.id(), session.id())).isFalse();
        assertThat(resolver.isAdminOfSession(admin.id(), UUID.randomUUID())).isFalse();
        assertThat(versions.currentVersion(session.id())).isEqualTo(1L);

        UUID unknown = UUID.randomUUID();
        assertThatThrownBy(() -> query.snapshot(unknown)).isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).code()).isEqualTo(ProblemCode.SESSION_NOT_FOUND);
        assertThatThrownBy(() -> query.state(unknown)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> query.timing(unknown)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> query.world(unknown)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> versions.currentVersion(unknown)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> query.lockForPlayerCommand(unknown)).isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).code()).isEqualTo(ProblemCode.SESSION_NOT_FOUND);
        query.requireOwnedBy(admin.id(), session.id());
        assertThatThrownBy(() -> query.requireOwnedBy(other.id(), session.id())).isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).code()).isEqualTo(ProblemCode.FORBIDDEN);
        assertThatThrownBy(() -> query.requireOwnedBy(admin.id(), unknown)).isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).code()).isEqualTo(ProblemCode.SESSION_NOT_FOUND);
    }
}
