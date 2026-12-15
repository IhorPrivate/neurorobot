package ua.nure.neurorobot.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.invocation.InvocationOnMock;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionWorld;
import ua.nure.neurorobot.wallet.RoboticsShop;
import ua.nure.neurorobot.wallet.dto.WalletReason;
import ua.nure.neurorobot.wallet.dto.WalletSourceType;
import ua.nure.neurorobot.wallet.dto.WalletTransactionDto;
import ua.nure.neurorobot.worlds.sdk.EconomyPolicy;
import ua.nure.neurorobot.worlds.service.WorldConfigService;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

/** The earning rules of robotics 1.0.0 on a mocked ledger (rows U10 to U17). */
class EarningRulesTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");

    private final UUID participantId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final UUID attemptId = UUID.randomUUID();

    private LedgerWalletService ledger;
    private WorldRegistry registry;
    private SessionQuery sessionQuery;
    private ParticipantDirectory directory;
    private EarningRules rules;

    @BeforeEach
    void setUp() {
        ledger = mock(LedgerWalletService.class);
        registry = mock(WorldRegistry.class);
        sessionQuery = mock(SessionQuery.class);
        directory = mock(ParticipantDirectory.class);
        WalletCatalogue catalogue = new WalletCatalogue(registry, mock(WorldConfigService.class), sessionQuery);
        rules = new EarningRules(ledger, catalogue, directory);
        when(directory.sessionIdOf(participantId)).thenReturn(sessionId);
        when(sessionQuery.world(sessionId)).thenReturn(new SessionWorld("robotics", "1.0.0", 1L));
        useEconomy(RoboticsShop.ECONOMY);
        doAnswer(invocation -> written(invocation, true)).when(ledger)
                .write(any(), any(), anyInt(), any(), any(), any(), any());
    }

    private void useEconomy(EconomyPolicy economy) {
        var adapter = RoboticsShop.adapter(economy);
        when(registry.get("robotics", "1.0.0")).thenReturn(adapter);
    }

    private static LedgerWrite written(InvocationOnMock invocation, boolean created) {
        Integer amount = invocation.getArgument(2);
        WalletReason reason = invocation.getArgument(3);
        WalletSourceType sourceType = invocation.getArgument(4);
        UUID sourceId = invocation.getArgument(5);
        return new LedgerWrite(new WalletTransactionDto(UUID.randomUUID(), amount, 100, reason, sourceType, sourceId, NOW), created);
    }

    private AttemptRewardInput input(int stage, boolean success, boolean firstSettled, boolean firstSuccess, boolean improved,
            List<String> bonus) {
        return new AttemptRewardInput(attemptId, stage, success, firstSettled, firstSuccess, improved, bonus);
    }

    @Test
    @DisplayName("U10 a first settled failure earns the participation grant only")
    void U10_firstSettledFailure_earnsParticipationOnly() {
        // red when the participation key loses the stage, or a failure also earns the first-success grant
        int earned = rules.grantForAttempt(participantId, input(1, false, true, true, false, null));

        assertThat(earned).isEqualTo(20);
        verify(ledger).write(sessionId, participantId, 20, WalletReason.ATTEMPT_PARTICIPATION, WalletSourceType.ATTEMPT,
                attemptId, "stage:1:participation");
        verifyNoMoreInteractions(ledger);
    }

    @Test
    @DisplayName("U11 a first success as first settled attempt earns participation and first success")
    void U11_firstSuccess_earnsParticipationAndFirstSuccess() {
        // red when the first-success grant is not paid, or paid without the success condition
        int earned = rules.grantForAttempt(participantId, input(1, true, true, true, false, List.of()));

        assertThat(earned).isEqualTo(60);
        verify(ledger).write(sessionId, participantId, 20, WalletReason.ATTEMPT_PARTICIPATION, WalletSourceType.ATTEMPT,
                attemptId, "stage:1:participation");
        verify(ledger).write(sessionId, participantId, 40, WalletReason.FIRST_SUCCESS, WalletSourceType.ATTEMPT,
                attemptId, "stage:1:first-success");
        verifyNoMoreInteractions(ledger);
    }

    @Test
    @DisplayName("U12 a later success that improves the best earns the personal-best grant keyed by the attempt")
    void U12_laterImprovingSuccess_earnsPersonalBest() {
        // red when the key is not attempt:<id>:best or another grant is paid with it
        int earned = rules.grantForAttempt(participantId, input(2, true, false, false, true, List.of()));

        assertThat(earned).isEqualTo(15);
        verify(ledger).write(sessionId, participantId, 15, WalletReason.PERSONAL_BEST, WalletSourceType.ATTEMPT,
                attemptId, "attempt:" + attemptId + ":best");
        verifyNoMoreInteractions(ledger);
    }

    @Test
    @DisplayName("U13 no personal best for a first success or for a failure")
    void U13_personalBest_isNeverPaidForFirstSuccessOrFailure() {
        // red when the personal best ignores !firstSuccessOfStage or the success condition
        int firstSuccess = rules.grantForAttempt(participantId, input(1, true, false, true, true, List.of()));
        int failure = rules.grantForAttempt(participantId, input(1, false, false, false, true, List.of()));

        assertThat(firstSuccess).isEqualTo(40);
        assertThat(failure).isZero();
        verify(ledger).write(sessionId, participantId, 40, WalletReason.FIRST_SUCCESS, WalletSourceType.ATTEMPT,
                attemptId, "stage:1:first-success");
        verifyNoMoreInteractions(ledger);
    }

    @Test
    @DisplayName("U14 a bonus id collected twice is paid once")
    void U14_bonusIds_arePaidOncePerId() {
        // red when the ids are iterated without distinct: b1 is paid twice
        int earned = rules.grantForAttempt(participantId, input(2, false, false, false, false, List.of("b1", "b2", "b1")));

        assertThat(earned).isEqualTo(20);
        ArgumentCaptor<String> keys = ArgumentCaptor.forClass(String.class);
        verify(ledger, times(2)).write(eq(sessionId), eq(participantId), eq(10), eq(WalletReason.BONUS_COLLECTED),
                eq(WalletSourceType.ATTEMPT), eq(attemptId), keys.capture());
        assertThat(keys.getAllValues()).containsExactly("stage:2:bonus:b1", "stage:2:bonus:b2");
    }

    @Test
    @DisplayName("U15 a write that was not created adds nothing to the returned sum")
    void U15_replayedWrite_addsNothing() {
        // red when every amount is summed, whether the row was created or found
        doAnswer(invocation -> written(invocation, false)).when(ledger)
                .write(any(), any(), anyInt(), any(), any(), any(), eq("stage:1:participation"));

        int earned = rules.grantForAttempt(participantId, input(1, true, true, true, false, List.of()));

        assertThat(earned).isEqualTo(40);
    }

    @Test
    @DisplayName("U16 a policy value of 0 skips that grant")
    void U16_zeroPolicyValue_isNotWritten() {
        // red when the zero check is removed: the ledger is called with amount 0
        useEconomy(new EconomyPolicy(100, 0, 0, 0, 0));

        int earned = rules.grantForAttempt(participantId, input(2, true, true, true, true, List.of("b1")));
        int improved = rules.grantForAttempt(participantId, input(2, true, false, false, true, List.of()));

        assertThat(earned).isZero();
        assertThat(improved).isZero();
        verifyNoInteractions(ledger);
    }

    @Test
    @DisplayName("U17 the economy is read through the participant's session and the world registry")
    void U17_economy_comesFromTheSessionsWorld() {
        // red when the economy is read from a constant world key instead of the session's world
        when(sessionQuery.world(sessionId)).thenReturn(new SessionWorld("other-world", "7.7.7", 1L));
        var otherAdapter = RoboticsShop.adapter(new EconomyPolicy(5, 7, 9, 3, 2));
        when(registry.get("other-world", "7.7.7")).thenReturn(otherAdapter);

        int earned = rules.grantForAttempt(participantId, input(1, false, true, false, false, null));

        assertThat(earned).isEqualTo(7);
        verify(registry).get("other-world", "7.7.7");
        verify(ledger).write(sessionId, participantId, 7, WalletReason.ATTEMPT_PARTICIPATION, WalletSourceType.ATTEMPT,
                attemptId, "stage:1:participation");
    }
}
