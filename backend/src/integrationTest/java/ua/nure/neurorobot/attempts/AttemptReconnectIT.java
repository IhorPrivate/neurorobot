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
    @DisplayName("T51 without a socket: the attempt list and the snapshot (activeAttempt.stepNo) show the run with the stored step count, afterwards a complete replay; the same start command again is a 201 replay")
    void reconnect_overRestOnly_seesTheRunAndTheReplayOfTheStart() throws Exception {
        // red when the list or the snapshot reports step count 0 for a running attempt (it would not match the stored steps)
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
        HttpResponse<String> during = playerGet(pupil, PLAYER + "/attempts?stage=1");
        int high = stepCount(attemptId);

        assertThat(during.statusCode()).as(during.body()).isEqualTo(200);
        JsonNode running = tree(during).path("items").get(0);
        assertThat(running.path("id").asString()).isEqualTo(attemptId.toString());
        assertThat(running.path("status").asString()).isIn("RUNNING", "SUCCESS");
        assertThat(running.path("steps").asInt()).isBetween(low, high).isGreaterThanOrEqualTo(3);

        int snapshotLow = stepCount(attemptId);
        HttpResponse<String> snapshot = playerGet(pupil, PLAYER + "/me/snapshot");
        int snapshotHigh = stepCount(attemptId);
        assertThat(snapshot.statusCode()).as(snapshot.body()).isEqualTo(200);
        JsonNode active = tree(snapshot).path("activeAttempt");
        if (active.isNull()) {
            // the run ended between the two reads
            assertThat(statusOf(attemptId)).isEqualTo("SUCCESS");
        } else {
            assertThat(active.path("id").asString()).isEqualTo(attemptId.toString());
            assertThat(active.path("stepNo").asInt()).isBetween(snapshotLow, snapshotHigh).isGreaterThanOrEqualTo(3);
        }

        awaitStatus(attemptId, "SUCCESS");

        assertThat(activeAttemptId(pupil.id())).isNull();
        assertThat(tree(playerGet(pupil, PLAYER + "/me/snapshot")).path("activeAttempt").isNull()).isTrue();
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
