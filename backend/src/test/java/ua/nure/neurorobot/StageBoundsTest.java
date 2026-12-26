package ua.nure.neurorobot;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.participants.dto.StageCompleteRequest;
import ua.nure.neurorobot.participants.dto.StageProgressDto;
import ua.nure.neurorobot.scores.dto.LeaderboardRowDto;
import ua.nure.neurorobot.sessions.dto.SessionSnapshot;
import ua.nure.neurorobot.sessions.dto.UnlockStageRequest;
import ua.nure.neurorobot.sync.dto.DashboardAnalyticsDto;
import ua.nure.neurorobot.worlds.dto.WorldSummaryDto;

/**
 * Rows U04 and U05: the stage bounds of the request and response records. Every component a row does not name is null,
 * so only the violations of the named property are looked at.
 */
class StageBoundsTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        factory.close();
    }

    private static boolean violates(Object bean, String property) {
        return validator.validate(bean).stream()
                .anyMatch(violation -> violation.getPropertyPath().iterator().next().getName().equals(property));
    }

    private static UnlockStageRequest unlock(int stage) {
        return new UnlockStageRequest(null, null, stage);
    }

    private static StageCompleteRequest complete(int stage) {
        return new StageCompleteRequest(null, null, stage);
    }

    private static SessionSnapshot snapshot(int stage) {
        return new SessionSnapshot(null, null, null, stage, null, null, null, null, null, null, null, null, null, null, null);
    }

    private static StageProgressDto progress(int stageNo) {
        return new StageProgressDto(stageNo, null, null, null, null, null);
    }

    private static LeaderboardRowDto row(int completedStages) {
        return new LeaderboardRowDto(null, null, null, null, null, null, completedStages, null, null);
    }

    private static WorldSummaryDto world(int levels) {
        return new WorldSummaryDto(null, null, null, null, null, Collections.nCopies(levels, null));
    }

    private static DashboardAnalyticsDto analytics(List<Integer> counts) {
        return new DashboardAnalyticsDto(null, null, null, null, null, null, counts, null, null, null, null, null, null, null);
    }

    // red when: UnlockStageRequest.stage is bounded by @Max(2L) again
    @Test
    @DisplayName("U04 unlock takes stage 2 to 5, stage completion 1 to 5")
    void U04_requestBounds() {
        assertThat(violates(unlock(1), "stage")).as("unlock 1").isTrue();
        assertThat(violates(unlock(2), "stage")).as("unlock 2").isFalse();
        assertThat(violates(unlock(5), "stage")).as("unlock 5").isFalse();
        assertThat(violates(unlock(6), "stage")).as("unlock 6").isTrue();
        assertThat(violates(complete(0), "stage")).as("complete 0").isTrue();
        assertThat(violates(complete(1), "stage")).as("complete 1").isFalse();
        assertThat(violates(complete(5), "stage")).as("complete 5").isFalse();
        assertThat(violates(complete(6), "stage")).as("complete 6").isTrue();
    }

    // red when: WorldSummaryDto.levels is bounded by @Size(min = 2, max = 2) again
    @Test
    @DisplayName("U05 the response records allow five levels and no more")
    void U05_responseBounds() {
        assertThat(violates(snapshot(6), "stage")).as("snapshot 6").isFalse();
        assertThat(violates(snapshot(7), "stage")).as("snapshot 7").isTrue();
        assertThat(violates(progress(5), "stageNo")).as("progress 5").isFalse();
        assertThat(violates(progress(6), "stageNo")).as("progress 6").isTrue();
        assertThat(violates(row(5), "completedStages")).as("row 5").isFalse();
        assertThat(violates(row(6), "completedStages")).as("row 6").isTrue();
        assertThat(violates(world(1), "levels")).as("1 level").isTrue();
        assertThat(violates(world(5), "levels")).as("5 levels").isFalse();
        assertThat(violates(world(6), "levels")).as("6 levels").isTrue();
        assertThat(violates(analytics(Collections.nCopies(1, 0)), "stageSuccessCounts")).as("1 count").isTrue();
        assertThat(violates(analytics(Collections.nCopies(2, 0)), "stageSuccessCounts")).as("2 counts").isFalse();
        assertThat(violates(analytics(Collections.nCopies(5, 0)), "stageSuccessCounts")).as("5 counts").isFalse();
        assertThat(violates(analytics(Collections.nCopies(6, 0)), "stageSuccessCounts")).as("6 counts").isTrue();
        assertThat(violates(analytics(List.of(0, 101)), "stageSuccessCounts")).as("entry 101").isTrue();
    }
}
