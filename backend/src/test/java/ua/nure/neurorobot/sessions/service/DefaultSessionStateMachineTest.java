package ua.nure.neurorobot.sessions.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.dto.StageStatus;

/** Rows U01 to U06: tables d.1 (transitions) and d.2 (guards) of the architecture. */
class DefaultSessionStateMachineTest {

    private static final long VERSION = 7L;

    private static final SessionState LOBBY = new SessionState(SessionStatus.LOBBY, 0, false, VERSION);
    private static final SessionState STAGE_1 = new SessionState(SessionStatus.ACTIVE, 1, false, VERSION);
    private static final SessionState STAGE_2 = new SessionState(SessionStatus.ACTIVE, 2, false, VERSION);
    private static final SessionState STAGE_1_PAUSED = new SessionState(SessionStatus.ACTIVE, 1, true, VERSION);
    private static final SessionState STAGE_2_PAUSED = new SessionState(SessionStatus.ACTIVE, 2, true, VERSION);
    private static final SessionState FINISHED = new SessionState(SessionStatus.FINISHED, 3, false, VERSION);
    private static final SessionState CANCELLED_FROM_LOBBY = new SessionState(SessionStatus.CANCELLED, 0, false, VERSION);
    private static final SessionState CANCELLED_FROM_STAGE_2 = new SessionState(SessionStatus.CANCELLED, 2, false, VERSION);

    private static final Map<String, SessionState> STATES = new LinkedHashMap<>();
    private static final Map<String, SessionState> LEGAL = new LinkedHashMap<>();

    static {
        STATES.put("LOBBY", LOBBY);
        STATES.put("STAGE_1", STAGE_1);
        STATES.put("STAGE_2", STAGE_2);
        STATES.put("STAGE_1_PAUSED", STAGE_1_PAUSED);
        STATES.put("STAGE_2_PAUSED", STAGE_2_PAUSED);
        STATES.put("FINISHED", FINISHED);
        STATES.put("CANCELLED_FROM_LOBBY", CANCELLED_FROM_LOBBY);
        STATES.put("CANCELLED_FROM_STAGE_2", CANCELLED_FROM_STAGE_2);

        long next = VERSION + 1;
        legal("LOBBY", SessionCommand.START, SessionStatus.ACTIVE, 1, false, next);
        legal("STAGE_1", SessionCommand.PAUSE, SessionStatus.ACTIVE, 1, true, next);
        legal("STAGE_2", SessionCommand.PAUSE, SessionStatus.ACTIVE, 2, true, next);
        legal("STAGE_1_PAUSED", SessionCommand.RESUME, SessionStatus.ACTIVE, 1, false, next);
        legal("STAGE_2_PAUSED", SessionCommand.RESUME, SessionStatus.ACTIVE, 2, false, next);
        legal("STAGE_1", SessionCommand.UNLOCK, SessionStatus.ACTIVE, 2, false, next);
        legal("STAGE_1_PAUSED", SessionCommand.UNLOCK, SessionStatus.ACTIVE, 2, true, next);
        legal("STAGE_1", SessionCommand.FINISH, SessionStatus.FINISHED, 3, false, next);
        legal("STAGE_2", SessionCommand.FINISH, SessionStatus.FINISHED, 3, false, next);
        legal("STAGE_1_PAUSED", SessionCommand.FINISH, SessionStatus.FINISHED, 3, false, next);
        legal("STAGE_2_PAUSED", SessionCommand.FINISH, SessionStatus.FINISHED, 3, false, next);
        legal("LOBBY", SessionCommand.CANCEL, SessionStatus.CANCELLED, 0, false, next);
        legal("STAGE_1", SessionCommand.CANCEL, SessionStatus.CANCELLED, 1, false, next);
        legal("STAGE_2", SessionCommand.CANCEL, SessionStatus.CANCELLED, 2, false, next);
        legal("STAGE_1_PAUSED", SessionCommand.CANCEL, SessionStatus.CANCELLED, 1, false, next);
        legal("STAGE_2_PAUSED", SessionCommand.CANCEL, SessionStatus.CANCELLED, 2, false, next);
    }

    private static void legal(String from, SessionCommand command, SessionStatus status, int stage, boolean paused, long version) {
        LEGAL.put(from + "/" + command, new SessionState(status, stage, paused, version));
    }

    private final DefaultSessionStateMachine machine = new DefaultSessionStateMachine();

    // ---- U01 to U03: transitions

    // red when: any of the 16 cells yields another status, stage, pause flag or version (for example UNLOCK from a
    // paused stage 1 clears the pause)
    @Test
    void U01_transition_everyLegalCell_givesItsTargetStateAndVersionPlusOne() {
        assertThat(LEGAL).hasSize(16);

        for (Map.Entry<String, SessionState> cell : LEGAL.entrySet()) {
            String[] key = cell.getKey().split("/");
            SessionState result = machine.transition(STATES.get(key[0]), SessionCommand.valueOf(key[1]));

            assertThat(result).as(cell.getKey()).isEqualTo(cell.getValue());
        }
    }

    // red when: any of the 32 empty cells is accepted (for example CANCEL from CANCELLED), by transition or by assertTransition
    @Test
    void U02_transition_everyEmptyCell_throwsIllegalTransition() {
        int empty = 0;
        for (Map.Entry<String, SessionState> state : STATES.entrySet()) {
            for (SessionCommand command : SessionCommand.values()) {
                if (LEGAL.containsKey(state.getKey() + "/" + command)) {
                    continue;
                }
                empty++;
                String cell = state.getKey() + "/" + command;
                assertThatThrownBy(() -> machine.transition(state.getValue(), command))
                        .as(cell).isInstanceOf(IllegalTransitionException.class);
                assertThatThrownBy(() -> machine.assertTransition(state.getValue(), command))
                        .as(cell).isInstanceOf(IllegalTransitionException.class);
            }
        }

        assertThat(empty).isEqualTo(STATES.size() * SessionCommand.values().length - LEGAL.size());
        assertThatThrownBy(() -> machine.transition(CANCELLED_FROM_STAGE_2, SessionCommand.CANCEL))
                .hasMessageContaining("CANCEL").hasMessageContaining("CANCELLED");
        assertThatThrownBy(() -> machine.transition(STAGE_1_PAUSED, SessionCommand.PAUSE))
                .hasMessageContaining("(paused)");
    }

    // red when: FINISH keeps the stage or the pause flag, CANCEL changes the stage or keeps the pause, or assertTransition
    // disagrees with transition about a legal cell
    @Test
    void U03_transition_finishAndCancel_sideColumnsAndAssertTransitionAgree() {
        SessionState finished = machine.transition(STAGE_2_PAUSED, SessionCommand.FINISH);
        SessionState cancelledAtStage2 = machine.transition(STAGE_2_PAUSED, SessionCommand.CANCEL);
        SessionState cancelledInLobby = machine.transition(LOBBY, SessionCommand.CANCEL);

        assertThat(finished.stage()).isEqualTo(3);
        assertThat(finished.paused()).isFalse();
        assertThat(cancelledAtStage2.stage()).isEqualTo(2);
        assertThat(cancelledAtStage2.paused()).isFalse();
        assertThat(cancelledInLobby.stage()).isZero();
        for (String cell : LEGAL.keySet()) {
            String[] key = cell.split("/");
            machine.assertTransition(STATES.get(key[0]), SessionCommand.valueOf(key[1]));
        }
    }

    // ---- U04 to U06: guards

    private interface Guard {
        GuardResult check(DefaultSessionStateMachine machine, SessionState session, ParticipantActivity participant);
    }

    private static final Map<String, Guard> GUARDS = new LinkedHashMap<>();

    static {
        GUARDS.put("canBuy", DefaultSessionStateMachine::canBuy);
        GUARDS.put("canEditArchitecture", DefaultSessionStateMachine::canEditArchitecture);
        GUARDS.put("canEditWeights", DefaultSessionStateMachine::canEditWeights);
        GUARDS.put("canTrain", DefaultSessionStateMachine::canTrain);
        GUARDS.put("canStartAttempt", DefaultSessionStateMachine::canStartAttempt);
    }

    private static ParticipantActivity activity(int stage, StageStatus status, int used, int max, boolean attemptRunning,
                                                boolean trainingActive, boolean hasModel, boolean weightsEditable) {
        return new ParticipantActivity(stage, status, used, max, attemptRunning, trainingActive, hasModel, weightsEditable);
    }

    /** A participant who may do everything at stage 1. */
    private static ParticipantActivity free() {
        return activity(1, StageStatus.OPEN, 0, 3, false, false, true, true);
    }

    private void expectDenied(SessionState session, ParticipantActivity participant, DenialReason reason, String why) {
        for (Map.Entry<String, Guard> guard : GUARDS.entrySet()) {
            GuardResult result = guard.getValue().check(machine, session, participant);

            assertThat(result.allowed()).as(guard.getKey() + " " + why).isFalse();
            assertThat(result.reason()).as(guard.getKey() + " " + why).isEqualTo(reason);
        }
    }

    // red when: the rows of d.2 are checked in another order (for example the pause row before the status rows), or one
    // guard skips a shared row
    @Test
    void U04_guards_sharedRowsAreCheckedTopDown_firstReasonWins() {
        expectDenied(STAGE_1_PAUSED, activity(1, StageStatus.OPEN, 0, 3, true, true, true, true),
                DenialReason.SESSION_PAUSED, "paused with a running attempt");
        expectDenied(new SessionState(SessionStatus.LOBBY, 0, true, VERSION), free(),
                DenialReason.SESSION_NOT_ACTIVE, "lobby wins over pause");
        expectDenied(LOBBY, activity(1, StageStatus.OPEN, 0, 3, true, true, true, true),
                DenialReason.SESSION_NOT_ACTIVE, "lobby with a running attempt");
        expectDenied(new SessionState(SessionStatus.FINISHED, 3, true, VERSION), free(),
                DenialReason.SESSION_FINISHED, "finished wins over pause");
        expectDenied(FINISHED, free(), DenialReason.SESSION_FINISHED, "finished");
        expectDenied(CANCELLED_FROM_STAGE_2, free(), DenialReason.SESSION_FINISHED, "cancelled");
        expectDenied(STAGE_2, activity(1, StageStatus.OPEN, 0, 3, true, true, true, true),
                DenialReason.STAGE_NOT_OPEN, "participant stage differs, attempt running");
        for (StageStatus status : new StageStatus[] {StageStatus.LOCKED, StageStatus.WAITING, StageStatus.CLOSED}) {
            expectDenied(STAGE_1, activity(1, status, 0, 3, true, false, true, true),
                    DenialReason.STAGE_NOT_OPEN, "stage status " + status);
        }
        expectDenied(STAGE_1, activity(1, StageStatus.OPEN, 0, 3, true, true, true, true),
                DenialReason.ATTEMPT_RUNNING, "attempt wins over training");
        expectDenied(STAGE_1, activity(1, StageStatus.OPEN, 0, 3, false, true, true, true),
                DenialReason.TRAINING_ACTIVE, "training");
        for (Map.Entry<String, Guard> guard : GUARDS.entrySet()) {
            assertThat(guard.getValue().check(machine, STAGE_1, free()).allowed()).as(guard.getKey() + " free").isTrue();
            assertThat(guard.getValue().check(machine, STAGE_2, activity(2, StageStatus.OPEN, 0, 3, false, false, true, true)).allowed())
                    .as(guard.getKey() + " free at stage 2").isTrue();
        }
    }

    // red when: the attempt limit uses '>' (the boundary max is allowed), NO_MODEL and WEIGHT_NOT_EDITABLE swap, or buying
    // and architecture edits ask for a model
    @Test
    void U05_guards_modelWeightsAndAttemptColumns_andTheLimitBoundary() {
        ParticipantActivity noModelNoWeights = activity(1, StageStatus.OPEN, 0, 3, false, false, false, false);
        ParticipantActivity noModelWeights = activity(1, StageStatus.OPEN, 0, 3, false, false, false, true);
        ParticipantActivity modelNoWeights = activity(1, StageStatus.OPEN, 0, 3, false, false, true, false);

        assertThat(machine.canEditWeights(STAGE_1, noModelNoWeights).reason()).isEqualTo(DenialReason.WEIGHT_NOT_EDITABLE);
        assertThat(machine.canEditWeights(STAGE_1, modelNoWeights).reason()).isEqualTo(DenialReason.WEIGHT_NOT_EDITABLE);
        assertThat(machine.canEditWeights(STAGE_1, noModelWeights).reason()).isEqualTo(DenialReason.NO_MODEL);
        assertThat(machine.canEditWeights(STAGE_1, free()).allowed()).isTrue();
        assertThat(machine.canTrain(STAGE_1, noModelWeights).reason()).isEqualTo(DenialReason.NO_MODEL);
        assertThat(machine.canStartAttempt(STAGE_1, noModelWeights).reason()).isEqualTo(DenialReason.NO_MODEL);
        assertThat(machine.canBuy(STAGE_1, noModelNoWeights).allowed()).isTrue();
        assertThat(machine.canEditArchitecture(STAGE_1, noModelNoWeights).allowed()).isTrue();
        assertThat(machine.canTrain(STAGE_1, modelNoWeights).allowed()).isTrue();

        assertThat(machine.canStartAttempt(STAGE_1, activity(1, StageStatus.OPEN, 2, 3, false, false, true, true)).allowed())
                .as("max - 1 attempts used").isTrue();
        GuardResult atMax = machine.canStartAttempt(STAGE_1, activity(1, StageStatus.OPEN, 3, 3, false, false, true, true));
        assertThat(atMax.allowed()).as("max attempts used").isFalse();
        assertThat(atMax.reason()).isEqualTo(DenialReason.ATTEMPT_LIMIT_REACHED);
        assertThat(machine.canStartAttempt(STAGE_1, activity(1, StageStatus.OPEN, 4, 3, false, false, true, true)).reason())
                .isEqualTo(DenialReason.ATTEMPT_LIMIT_REACHED);
        assertThat(machine.canStartAttempt(STAGE_1, activity(1, StageStatus.OPEN, 3, 3, false, false, false, true)).reason())
                .as("no model is reported before the limit").isEqualTo(DenialReason.NO_MODEL);
        assertThat(machine.canBuy(STAGE_1, activity(1, StageStatus.OPEN, 3, 3, false, false, true, true)).allowed())
                .as("the attempt limit is no business of buying").isTrue();
    }

    // red when: '>' replaces '>=' (a full session still accepts), a finished or cancelled session is joinable, or
    // LOBBY / paused ACTIVE are refused
    @Test
    void U06_canJoin_overAndFullSessionsAreRefused_roomAnywhereElseIsAllowed() {
        assertThat(machine.canJoin(FINISHED, 0, 40).reason()).isEqualTo(DenialReason.SESSION_NOT_JOINABLE);
        assertThat(machine.canJoin(CANCELLED_FROM_LOBBY, 0, 40).reason()).isEqualTo(DenialReason.SESSION_NOT_JOINABLE);
        assertThat(machine.canJoin(FINISHED, 40, 40).reason()).as("over wins over full").isEqualTo(DenialReason.SESSION_NOT_JOINABLE);
        assertThat(machine.canJoin(LOBBY, 40, 40).reason()).isEqualTo(DenialReason.SESSION_FULL);
        assertThat(machine.canJoin(STAGE_1, 41, 40).reason()).isEqualTo(DenialReason.SESSION_FULL);
        assertThat(machine.canJoin(LOBBY, 39, 40).allowed()).isTrue();
        assertThat(machine.canJoin(LOBBY, 0, 40).allowed()).isTrue();
        assertThat(machine.canJoin(STAGE_1, 10, 40).allowed()).isTrue();
        assertThat(machine.canJoin(STAGE_1_PAUSED, 10, 40).allowed()).isTrue();
    }
}
