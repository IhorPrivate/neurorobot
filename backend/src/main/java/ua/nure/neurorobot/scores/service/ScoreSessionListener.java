package ua.nure.neurorobot.scores.service;

import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import ua.nure.neurorobot.events.api.ParticipantJoined;
import ua.nure.neurorobot.events.api.SessionFinished;
import ua.nure.neurorobot.events.api.SessionStarted;
import ua.nure.neurorobot.events.api.StageUnlocked;

/** Reacts to session events in the transaction that raised them (listener order 60). */
@Component
class ScoreSessionListener {

    private final LeaderboardPublisher publisher;
    private final ScoreService scores;

    /**
     * @param publisher debounced publication
     * @param scores    score service
     */
    ScoreSessionListener(LeaderboardPublisher publisher, ScoreService scores) {
        this.publisher = publisher;
        this.scores = scores;
    }

    /** @param event the session started; the table is published after commit */
    @EventListener
    @Order(60)
    void onStarted(SessionStarted event) {
        publisher.requestPublication(event.sessionId());
    }

    /** @param event a stage was unlocked; the table is published after commit */
    @EventListener
    @Order(60)
    void onStageUnlocked(StageUnlocked event) {
        publisher.requestPublication(event.sessionId());
    }

    /** @param event a participant joined; the table is published after commit */
    @EventListener
    @Order(60)
    void onJoined(ParticipantJoined event) {
        publisher.requestPublication(event.sessionId());
    }

    /** @param event the session finished; the final table is frozen in the same transaction */
    @EventListener
    @Order(60)
    void onFinished(SessionFinished event) {
        scores.freezeFinal(event.sessionId());
    }
}
