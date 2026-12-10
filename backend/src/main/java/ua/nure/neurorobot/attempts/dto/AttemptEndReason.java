package ua.nure.neurorobot.attempts.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** GOAL - finish reached. LOOP - the frozen model returned to a state it had already been in. TICK_LIMIT - step limit. STAGE_CLOSED and SESSION_FINISHED - aborted by the teacher's transition. */
@Schema(description = "GOAL - finish reached. LOOP - the frozen model returned to a state it had already been in. TICK_LIMIT - step limit. STAGE_CLOSED and SESSION_FINISHED - aborted by the teacher's transition.")
public enum AttemptEndReason {
    GOAL,
    LOOP,
    TICK_LIMIT,
    STAGE_CLOSED,
    SESSION_FINISHED
}
