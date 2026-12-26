package ua.nure.neurorobot.wallet;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.models.dto.ModelDto;
import ua.nure.neurorobot.models.dto.ModelOrigin;
import ua.nure.neurorobot.models.service.ModelCommands;
import ua.nure.neurorobot.participants.service.CommandOutcome;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.participants.service.ParticipantStateService;
import ua.nure.neurorobot.participants.service.PlayerCommand;
import ua.nure.neurorobot.participants.service.PlayerCommandExecutor;
import ua.nure.neurorobot.participants.service.PlayerContext;
import ua.nure.neurorobot.scores.service.QuietLeaderboardConfig;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.dto.StageStatus;
import ua.nure.neurorobot.sessions.service.GuardResult;
import ua.nure.neurorobot.sessions.service.ParticipantActivity;
import ua.nure.neurorobot.sessions.service.DefaultSessionQuery;
import ua.nure.neurorobot.sessions.service.SessionState;
import ua.nure.neurorobot.sessions.service.SessionStateMachine;
import ua.nure.neurorobot.sessions.service.SessionWorld;
import ua.nure.neurorobot.support.AbstractIT;
import ua.nure.neurorobot.wallet.dto.WalletReason;
import ua.nure.neurorobot.wallet.dto.WalletSourceType;
import ua.nure.neurorobot.wallet.service.WalletService;
import ua.nure.neurorobot.worlds.dto.WorldLevelSummaryDto;
import ua.nure.neurorobot.worlds.dto.WorldSummaryDto;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.sdk.WorldType;
import ua.nure.neurorobot.worlds.service.WorldConfigService;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

/**
 * Base of the wallet integration tests: the real wallet beans on real PostgreSQL, with the eight ports of other modules
 * mocked so that all wallet ITs share one extra application context. The mocks are wired to behave like the real ports
 * where the wallet depends on it: {@code adjustBalance} is real SQL on {@code participant_state}; {@code execute} runs the
 * handler in a transaction with a context read from the database and, on purpose, takes no row lock; the world is the
 * robotics 1.1.0 economy and shop. Every test gets a fresh fixture (session, participant, two models), deleted afterwards.
 */
@Import(QuietLeaderboardConfig.class)
public abstract class AbstractWalletIT extends AbstractIT {

    /** Upper bound of every wait for something that must happen, in seconds. */
    protected static final long WAIT = 20;

    @MockitoBean
    protected PlayerCommandExecutor executor;

    @MockitoBean
    protected ParticipantStateService participantState;

    @MockitoBean
    protected ParticipantDirectory directory;

    @MockitoBean
    protected DefaultSessionQuery sessionQuery;

    @MockitoBean
    protected SessionStateMachine stateMachine;

    @MockitoBean
    protected ModelCommands modelCommands;

    @MockitoBean
    protected WorldConfigService worldConfig;

    @MockitoBean
    protected WorldRegistry worldRegistry;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected PlatformTransactionManager transactionManager;

    @Autowired
    protected WalletService walletService;

    /** The stage the fake participant context reports; tests set it before they act. */
    protected volatile int stage = 2;

    protected WalletFixture fixture;
    protected UUID participantId;
    protected UUID sessionId;

    @BeforeEach
    void wireWalletPorts() {
        fixture = WalletFixture.create(jdbc);
        participantId = fixture.participantId();
        sessionId = fixture.sessionId();
        stage = 2;
        WorldAdapter adapter = RoboticsShop.adapter(RoboticsShop.ECONOMY);
        ModelDto model = modelDto(fixture.modelId());

        when(directory.sessionIdOf(any())).thenReturn(sessionId);
        when(directory.context(any())).thenAnswer(invocation -> readContext(invocation.getArgument(0)));
        when(sessionQuery.world(any())).thenReturn(new SessionWorld(fixture.session().worldKey(), RoboticsShop.WORLD_VERSION, 42L));
        when(stateMachine.canBuy(any(), any())).thenReturn(GuardResult.allow());
        when(worldRegistry.get(anyString(), anyString())).thenReturn(adapter);
        when(worldConfig.worldSummary(anyString(), anyString())).thenReturn(worldOf(2));
        when(worldConfig.getStageDefinition(anyString(), anyString(), anyInt()))
                .thenAnswer(invocation -> RoboticsShop.level(invocation.getArgument(2)));
        when(worldConfig.getAllowedUpgrades(anyString(), anyString(), anyInt())).thenAnswer(invocation -> {
            Integer atStage = invocation.getArgument(2);
            return RoboticsShop.soldAt(atStage);
        });
        when(modelCommands.extendObservations(any(), any())).thenReturn(model);
        when(participantState.adjustBalance(any(), anyInt())).thenAnswer(invocation -> {
            UUID id = invocation.getArgument(0);
            Integer delta = invocation.getArgument(1);
            return adjustBalance(id, delta);
        });
        when(executor.execute(any(PlayerCommand.class), any(), any())).thenAnswer(invocation -> {
            PlayerCommand command = invocation.getArgument(0);
            Function<PlayerContext, Object> handler = invocation.getArgument(2);
            return new TransactionTemplate(transactionManager).execute(
                    status -> new CommandOutcome<>(200, handler.apply(readContext(command.participantId())), false));
        });
    }

    /** A world summary with the levels 1 to {@code levels}. */
    protected static WorldSummaryDto worldOf(int levels) {
        return new WorldSummaryDto(RoboticsShop.WORLD_KEY, RoboticsShop.WORLD_VERSION, "Robotics", "d", WorldType.GRID_NAVIGATION,
                IntStream.rangeClosed(1, levels).mapToObj(i -> new WorldLevelSummaryDto(i, "Level " + i)).toList());
    }

    @AfterEach
    void deleteWalletFixture() {
        fixture.delete(jdbc);
    }

    /** What the real balance port does: one atomic UPDATE that refuses a negative result. */
    protected int adjustBalance(UUID id, int delta) {
        ResultSetExtractor<Integer> first = rs -> rs.next() ? rs.getInt(1) : null;
        Integer after = jdbc.query("UPDATE participant_state SET wallet_balance = wallet_balance + ? "
                + "WHERE participant_id = ? AND wallet_balance + ? >= 0 RETURNING wallet_balance", first, delta, id, delta);
        if (after == null) {
            throw new ApiException(ProblemCode.INSUFFICIENT_BALANCE, "The balance does not cover the price.");
        }
        return after;
    }

    /** The player context as the pipeline would read it: balance and versions from the database, stage from the test. */
    protected PlayerContext readContext(UUID id) {
        Integer balance = jdbc.queryForObject("SELECT wallet_balance FROM participant_state WHERE participant_id = ?",
                Integer.class, id);
        Long version = jdbc.queryForObject("SELECT state_version FROM participant_state WHERE participant_id = ?",
                Long.class, id);
        int atStage = stage;
        return new PlayerContext(id, sessionId, new SessionState(SessionStatus.ACTIVE, atStage, false, 5),
                new ParticipantActivity(atStage, StageStatus.OPEN, 0, 3, false, false, true, true),
                fixture.session().worldKey(), RoboticsShop.WORLD_VERSION, fixture.modelId(), balance, version, version + 1);
    }

    /** A model version answer for a purchase; the id is a real {@code model_versions} row of the fixture. */
    protected static ModelDto modelDto(UUID id) {
        return new ModelDto(id, 2, null, null, 2, ModelOrigin.UPGRADE, (ModelArchitecture) null, (ModelParameters) null,
                "sha", Instant.now());
    }

    /** Grants through the real ledger bean. */
    protected void grant(int amount, String key) {
        walletService.grant(participantId, amount, WalletReason.START_BUDGET, WalletSourceType.SESSION, sessionId, key);
    }

    /** The balance head. */
    protected int head() {
        Integer head = jdbc.queryForObject("SELECT wallet_balance FROM participant_state WHERE participant_id = ?",
                Integer.class, participantId);
        return head;
    }

    /** Number of ledger rows of the participant, optionally of one reason. */
    protected int ledgerRows(String reason) {
        Integer rows = reason == null
                ? jdbc.queryForObject("SELECT count(*) FROM wallet_transactions WHERE participant_id = ?", Integer.class, participantId)
                : jdbc.queryForObject("SELECT count(*) FROM wallet_transactions WHERE participant_id = ? AND reason = ?",
                        Integer.class, participantId, reason);
        return rows;
    }

    /** Sum of the ledger amounts of the participant. */
    protected long ledgerSum() {
        Long sum = jdbc.queryForObject("SELECT COALESCE(SUM(amount), 0) FROM wallet_transactions WHERE participant_id = ?",
                Long.class, participantId);
        return sum;
    }

    /** Number of purchase rows of the participant, optionally of one upgrade key. */
    protected int purchaseRows(String upgradeKey) {
        Integer rows = upgradeKey == null
                ? jdbc.queryForObject("SELECT count(*) FROM purchases WHERE participant_id = ?", Integer.class, participantId)
                : jdbc.queryForObject("SELECT count(*) FROM purchases WHERE participant_id = ? AND upgrade_key = ?",
                        Integer.class, participantId, upgradeKey);
        return rows;
    }

    /** Event types of the session's journal, oldest first. */
    protected List<String> journalTypes() {
        return jdbc.queryForList("SELECT event_type FROM game_events WHERE session_id = ? ORDER BY id", String.class, sessionId);
    }
}
