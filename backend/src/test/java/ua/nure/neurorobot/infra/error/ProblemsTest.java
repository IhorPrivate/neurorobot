package ua.nure.neurorobot.infra.error;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ProblemsTest {

    /** Table of architecture section b.6. */
    private static final Map<Integer, List<String>> STATUS_TABLE = Map.of(
            400, List.of("VALIDATION_FAILED", "MALFORMED_REQUEST"),
            401, List.of("UNAUTHENTICATED", "INVALID_CREDENTIALS", "RECOVERY_FAILED", "SCREEN_TOKEN_INVALID"),
            403, List.of("FORBIDDEN", "CSRF_INVALID"),
            404, List.of("SESSION_NOT_FOUND", "PARTICIPANT_NOT_FOUND", "MODEL_NOT_FOUND", "ATTEMPT_NOT_FOUND",
                    "TRAINING_JOB_NOT_FOUND", "WORLD_NOT_FOUND"),
            409, List.of("STATE_VERSION_CONFLICT", "COMMAND_ID_REUSED", "ILLEGAL_TRANSITION", "ACTIVE_SESSION_EXISTS",
                    "ALIAS_TAKEN", "SESSION_NOT_JOINABLE", "SESSION_NOT_IN_LOBBY", "SESSION_NOT_ACTIVE", "SESSION_PAUSED",
                    "SESSION_FINISHED", "STAGE_NOT_OPEN", "ATTEMPT_RUNNING", "TRAINING_ACTIVE"),
            422, List.of("ATTEMPT_LIMIT_REACHED", "NO_MODEL", "INSUFFICIENT_BALANCE", "ARCHITECTURE_NOT_ALLOWED",
                    "WEIGHT_NOT_EDITABLE", "WEIGHT_INDEX_OUT_OF_RANGE", "MODEL_VERSION_LIMIT", "ROLLBACK_TARGET_INVALID",
                    "OBSERVATION_SIZE_MISMATCH", "OBSERVATION_OUT_OF_RANGE", "PACK_NOT_AVAILABLE", "PACK_LIMIT_REACHED",
                    "STRATEGY_NOT_ALLOWED", "UPGRADE_NOT_AVAILABLE", "UPGRADE_ALREADY_OWNED", "ALIAS_REJECTED", "SESSION_FULL",
                    "WORLD_NOT_ACTIVE"),
            429, List.of("RATE_LIMITED"),
            500, List.of("INTERNAL_ERROR"));

    @Test
    void everyCode_hasTheStatusOfTheArchitectureTable() {
        int listed = 0;
        for (Map.Entry<Integer, List<String>> row : STATUS_TABLE.entrySet()) {
            for (String name : row.getValue()) {
                assertThat(ProblemCode.valueOf(name).httpStatus()).as(name).isEqualTo(row.getKey());
                listed++;
            }
        }
        assertThat(ProblemCode.values()).hasSize(listed);
    }

    @Test
    void of_buildsTypeTitleAndStatusFromTheCode() {
        ProblemDetail problem = Problems.of(ProblemCode.STATE_VERSION_CONFLICT, "stale", "/api/v1/player/ready");

        assertThat(problem.type()).isEqualTo("urn:neurorobot:problem:state-version-conflict");
        assertThat(problem.title()).isEqualTo("State version conflict");
        assertThat(problem.status()).isEqualTo(409);
        assertThat(problem.detail()).isEqualTo("stale");
        assertThat(problem.instance()).isEqualTo("/api/v1/player/ready");
        assertThat(problem.code()).isEqualTo(ProblemCode.STATE_VERSION_CONFLICT);
        assertThat(problem.errors()).isNull();
    }

    @Test
    void ofApiException_carriesTheCurrentStateVersion() {
        ProblemDetail problem = Problems.of(new ApiException(ProblemCode.STATE_VERSION_CONFLICT, "stale", 7L), "/x");

        assertThat(problem.currentStateVersion()).isEqualTo(7L);
        assertThat(problem.retryAfterSeconds()).isNull();
    }

    @Test
    void ofRateLimitedException_carriesRetryAfter() {
        ProblemDetail problem = Problems.of(new RateLimitedException(12), "/x");

        assertThat(problem.status()).isEqualTo(429);
        assertThat(problem.code()).isEqualTo(ProblemCode.RATE_LIMITED);
        assertThat(problem.retryAfterSeconds()).isEqualTo(12);
    }

    @Test
    void validation_listsTheFieldErrors() {
        ProblemDetail problem = Problems.validation(List.of(new FieldErrorDto("alias", "too short")), "/api/v1/join");

        assertThat(problem.status()).isEqualTo(400);
        assertThat(problem.code()).isEqualTo(ProblemCode.VALIDATION_FAILED);
        assertThat(problem.errors()).containsExactly(new FieldErrorDto("alias", "too short"));
    }

    @Test
    void notImplemented_is501() {
        ProblemDetail problem = Problems.notImplemented("X.y is not implemented yet", "/api/v1/join");

        assertThat(problem.status()).isEqualTo(501);
        assertThat(problem.type()).isEqualTo("urn:neurorobot:problem:not-implemented");
    }

    @Test
    void of_clipsALongDetailTo500Characters() {
        ProblemDetail problem = Problems.of(ProblemCode.INTERNAL_ERROR, "x".repeat(900), null);

        assertThat(problem.detail()).hasSize(500);
    }
}
