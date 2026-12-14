package ua.nure.neurorobot.attempts;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import ua.nure.neurorobot.simulation.ReferenceModels;

/** Row T51: a pupil without a socket still gets the whole truth from REST, and a repeated start command starts nothing. */
class AttemptReconnectIT extends AttemptItSupport {

    @Test
    @DisplayName("T51 without a socket: the snapshot shows the active attempt with the stored step count, afterwards none and a complete replay; the same start command again is a 201 replay")
    void reconnect_overRestOnly_seesTheRunAndTheReplayOfTheStart() throws Exception {
        // red when the active attempt reports step 0 (the snapshot would not match the stored steps)
        Lesson lesson = newLesson();
        Player pupil = join(lesson, "Pupil1", ReferenceModels.ref());
        startSession(lesson);
        UUID commandId = UUID.randomUUID();
        long version = participantVersion(pupil.id());
        HttpResponse<String> started = startRaw(pupil, commandId, version);
        assertThat(started.statusCode()).as(started.body()).isEqualTo(201);
        UUID attemptId = UUID.fromString(tree(started).path("attempt").path("id").asString());
        awaitSteps(attemptId, 3);

        int low = stepCount(attemptId);
        HttpResponse<String> during = playerGet(pupil, PLAYER + "/me/snapshot");
        int high = stepCount(attemptId);

        assertThat(during.statusCode()).as(during.body()).isEqualTo(200);
        JsonNode active = tree(during).path("activeAttempt");
        assertThat(active.path("id").asString()).isEqualTo(attemptId.toString());
        assertThat(active.path("stepNo").asInt()).isBetween(low, high).isGreaterThanOrEqualTo(3);
        assertThat(active.path("state").path("tick").asInt()).isEqualTo(active.path("stepNo").asInt());

        awaitStatus(attemptId, "SUCCESS");

        JsonNode after = tree(playerGet(pupil, PLAYER + "/me/snapshot"));
        assertThat(after.path("activeAttempt").isNull()).isTrue();
        JsonNode replay = tree(playerGet(pupil, PLAYER + "/attempts/" + attemptId + "/replay"));
        assertThat(replay.path("steps").size()).isEqualTo(9);
        assertThat(replay.path("attempt").path("status").asString()).isEqualTo("SUCCESS");
        assertThat(replay.path("attempt").path("coinsEarned").asInt()).isEqualTo(60);

        HttpResponse<String> again = startRaw(pupil, commandId, version);

        assertThat(again.statusCode()).as(again.body()).isEqualTo(201);
        assertThat(again.headers().firstValue("Idempotent-Replay")).contains("true");
        assertThat(tree(again).path("attempt").path("id").asString()).isEqualTo(attemptId.toString());
        assertThat(attemptRows(pupil.id())).isEqualTo(1);
        assertThat(attemptsUsed(pupil.id(), 1)).isEqualTo(1);
    }
}
