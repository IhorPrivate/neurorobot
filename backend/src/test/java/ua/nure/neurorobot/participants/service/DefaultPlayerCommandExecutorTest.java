package ua.nure.neurorobot.participants.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.participants.model.CommandReceipt;
import ua.nure.neurorobot.participants.model.CommandReceiptId;
import ua.nure.neurorobot.participants.repository.CommandReceiptRepository;

/** Rows U01 to U06: the command pipeline over a real {@link StateHead} on mocked repositories. */
class DefaultPlayerCommandExecutorTest {

    record Req(String value) {
    }

    record Body(String text, long version) {
    }

    private final JsonMapper mapper = JsonMapper.builder().build();
    private final HeadFixture fx = new HeadFixture();
    private final CommandReceiptRepository receipts = mock(CommandReceiptRepository.class);
    private final DefaultPlayerCommandExecutor executor =
            new DefaultPlayerCommandExecutor(fx.head, receipts, mapper, fx.clock);
    private final UUID commandId = UUID.randomUUID();

    @BeforeEach
    void begin() {
        fx.begin();
    }

    @AfterEach
    void end() {
        fx.end();
    }

    private PlayerCommand command(Object request, long expectedVersion) {
        return new PlayerCommand(fx.participantId, commandId, expectedVersion, "SET_READY", request, 200);
    }

    private String sha256(Object request) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(mapper.writeValueAsBytes(request)));
    }

    private CommandReceipt receipt(String type, String hash, int status, Body body) {
        CommandReceipt receipt = new CommandReceipt();
        receipt.setId(new CommandReceiptId(fx.participantId, commandId));
        receipt.setCommandType(type);
        receipt.setRequestHash(hash);
        receipt.setResponseStatus(status);
        receipt.setResultPayload(mapper.valueToTree(body));
        receipt.setStateVersionAfter(6L);
        receipt.setCreatedAt(HeadFixture.NOW);
        return receipt;
    }

    @Test
    @DisplayName("U01 execute locks the session (lockForPlayerCommand) before the participant state row (lockById)")
    void u01_execute_locksTheSessionBeforeTheStateRow() {
        // red when StateHead.lock takes the state row before the session lock (the two calls swapped)
        executor.execute(command(new Req("a"), 5L), Body.class, context -> new Body("ok", context.nextStateVersion()));

        InOrder order = inOrder(fx.sessions, fx.states);
        order.verify(fx.sessions).lockForPlayerCommand(fx.sessionId);
        order.verify(fx.states).lockById(fx.participantId);
    }

    @Test
    @DisplayName("U02 a known commandId with the same request answers the stored body and status, replayed, handler not called")
    void u02_execute_replaysTheStoredReceipt() throws Exception {
        // red when the receipt lookup is skipped: the handler runs again and the version grows
        Req request = new Req("a");
        when(receipts.findById(new CommandReceiptId(fx.participantId, commandId)))
                .thenReturn(Optional.of(receipt("SET_READY", sha256(request), 201, new Body("stored", 6L))));
        AtomicInteger calls = new AtomicInteger();

        CommandOutcome<Body> outcome = executor.execute(command(request, 5L), Body.class, context -> {
            calls.incrementAndGet();
            return new Body("fresh", 0L);
        });

        assertThat(outcome.replayed()).isTrue();
        assertThat(outcome.status()).isEqualTo(201);
        assertThat(outcome.body()).isEqualTo(new Body("stored", 6L));
        assertThat(calls).hasValue(0);
        assertThat(fx.state.getStateVersion()).isEqualTo(5L);
        verify(receipts, never()).save(any());
    }

    @Test
    @DisplayName("U03 the same commandId with another request or another command type answers COMMAND_ID_REUSED, handler not called")
    void u03_execute_rejectsAReusedCommandId() throws Exception {
        // red when the hash comparison (or the command type comparison) is ignored: the stored body is replayed
        when(receipts.findById(new CommandReceiptId(fx.participantId, commandId)))
                .thenReturn(Optional.of(receipt("SET_READY", sha256(new Req("a")), 200, new Body("stored", 6L))));
        AtomicInteger calls = new AtomicInteger();

        assertThatThrownBy(() -> executor.execute(command(new Req("b"), 5L), Body.class, context -> {
            calls.incrementAndGet();
            return new Body("fresh", 0L);
        })).isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.COMMAND_ID_REUSED));

        PlayerCommand otherType = new PlayerCommand(fx.participantId, commandId, 5L, "COMPLETE_STAGE", new Req("a"), 200);
        assertThatThrownBy(() -> executor.execute(otherType, Body.class, context -> {
            calls.incrementAndGet();
            return new Body("fresh", 0L);
        })).isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.COMMAND_ID_REUSED));
        assertThat(calls).hasValue(0);
    }

    @Test
    @DisplayName("U04 a stale expectedStateVersion answers STATE_VERSION_CONFLICT with the current version, no receipt, version unchanged")
    void u04_execute_rejectsAStaleVersion() {
        // red when the version check is removed: the handler runs and the version grows
        AtomicInteger calls = new AtomicInteger();

        assertThatThrownBy(() -> executor.execute(command(new Req("a"), 4L), Body.class, context -> {
            calls.incrementAndGet();
            return new Body("fresh", 0L);
        })).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.code()).isEqualTo(ProblemCode.STATE_VERSION_CONFLICT);
            assertThat(e.currentStateVersion()).isEqualTo(5L);
        });

        assertThat(calls).hasValue(0);
        assertThat(fx.state.getStateVersion()).isEqualTo(5L);
        verify(receipts, never()).save(any());
    }

    @Test
    @DisplayName("U05 success adds one to the version, gives the handler v and v+1, and stores a receipt with a 64-hex request hash")
    void u05_execute_success_bumpsOnceAndStoresReceipt() throws Exception {
        // red when the version grows by 2, or the hash is not the SHA-256 of the canonical JSON of the request
        AtomicReference<PlayerContext> seen = new AtomicReference<>();

        CommandOutcome<Body> outcome = executor.execute(command(new Req("a"), 5L), Body.class, context -> {
            seen.set(context);
            return new Body("done", context.nextStateVersion());
        });

        assertThat(outcome.replayed()).isFalse();
        assertThat(outcome.status()).isEqualTo(200);
        assertThat(outcome.body()).isEqualTo(new Body("done", 6L));
        assertThat(seen.get().stateVersion()).isEqualTo(5L);
        assertThat(seen.get().nextStateVersion()).isEqualTo(6L);
        assertThat(fx.state.getStateVersion()).isEqualTo(6L);
        ArgumentCaptor<CommandReceipt> saved = ArgumentCaptor.forClass(CommandReceipt.class);
        verify(receipts).save(saved.capture());
        CommandReceipt receipt = saved.getValue();
        assertThat(receipt.getId()).isEqualTo(new CommandReceiptId(fx.participantId, commandId));
        assertThat(receipt.getCommandType()).isEqualTo("SET_READY");
        assertThat(receipt.getRequestHash()).matches("^[0-9a-f]{64}$").isEqualTo(sha256(new Req("a")));
        assertThat(receipt.getResponseStatus()).isEqualTo(200);
        assertThat(receipt.getResultPayload()).isEqualTo(mapper.valueToTree(new Body("done", 6L)));
        assertThat(receipt.getStateVersionAfter()).isEqualTo(6L);

        fx.restart();
        executor.execute(command(new Req("b"), 6L), Body.class, context -> new Body("again", context.nextStateVersion()));

        ArgumentCaptor<CommandReceipt> both = ArgumentCaptor.forClass(CommandReceipt.class);
        verify(receipts, times(2)).save(both.capture());
        assertThat(both.getAllValues().get(1).getRequestHash()).isNotEqualTo(receipt.getRequestHash());
        assertThat(both.getAllValues().get(1).getStateVersionAfter()).isEqualTo(7L);
    }

    @Test
    @DisplayName("U06 a handler that throws an ApiException propagates it and no receipt is saved")
    void u06_execute_handlerFails_noReceipt() {
        // red when the receipt is saved before the handler runs
        ApiException failure = new ApiException(ProblemCode.SESSION_NOT_IN_LOBBY, "no");

        assertThatThrownBy(() -> executor.execute(command(new Req("a"), 5L), Body.class, context -> {
            throw failure;
        })).isSameAs(failure);

        verify(receipts, never()).save(any());
    }
}
