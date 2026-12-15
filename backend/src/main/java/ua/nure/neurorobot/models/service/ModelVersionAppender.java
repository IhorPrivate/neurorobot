package ua.nure.neurorobot.models.service;

import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import ua.nure.neurorobot.ai.ModelValidator;
import ua.nure.neurorobot.events.api.ModelVersionCreated;
import ua.nure.neurorobot.models.dto.ModelOrigin;
import ua.nure.neurorobot.models.model.ModelVersion;
import ua.nure.neurorobot.participants.service.ParticipantStateService;
import ua.nure.neurorobot.realtime.service.Audience;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;

/**
 * The one place that stores a new model version, makes it current and announces it. Runs inside the caller's
 * transaction (a player command, a state mutation or the join).
 */
@Component
class ModelVersionAppender {

    private final ModelVersionStore store;
    private final ModelValidator validator;
    private final ParticipantStateService participantState;
    private final ApplicationEventPublisher events;
    private final RealtimePublisher realtime;
    private final Clock clock;

    /**
     * @param store            persistence of versions
     * @param validator        shape, finiteness and range checks, hash
     * @param participantState owner of the current-model pointer
     * @param events           domain events
     * @param realtime         socket publisher
     * @param clock            application clock
     */
    ModelVersionAppender(
            ModelVersionStore store,
            ModelValidator validator,
            ParticipantStateService participantState,
            ApplicationEventPublisher events,
            RealtimePublisher realtime,
            Clock clock) {
        this.store = store;
        this.validator = validator;
        this.participantState = participantState;
        this.events = events;
        this.realtime = realtime;
        this.clock = clock;
    }

    /**
     * Validates, stores, makes current and announces a version.
     *
     * @param v                 the version to store
     * @param parameterClip     limit of every weight and bias
     * @param stateVersionAfter participant state version after the change, for {@code model.updated}
     * @return the stored version
     * @throws IllegalArgumentException when the parameters do not fit the architecture, are not finite or exceed the clip
     */
    ModelVersion append(NewModelVersion v, double parameterClip, long stateVersionAfter) {
        validator.validateDimensions(v.architecture(), v.parameters());
        validator.validateFinite(v.parameters());
        validator.validateRanges(v.parameters(), parameterClip);
        String sha = validator.computeHash(v.parameters());
        Instant now = clock.instant();
        ModelVersion saved = store.save(v, sha, now);
        participantState.setCurrentModel(v.participantId(), saved.getId());
        events.publishEvent(new ModelVersionCreated(
                v.sessionId(), v.participantId(), saved.getId(), saved.getRevision(), v.origin().name(), v.stageNo(), now));
        if (v.origin() != ModelOrigin.INITIAL) {
            realtime.publishAfterCommit(new RealtimeMessage(
                    v.sessionId(),
                    EnumSet.of(Audience.PLAYER, Audience.ADMIN),
                    v.participantId(),
                    "model.updated",
                    ModelMapper.toUpdatedData(saved, stateVersionAfter)));
        }
        return saved;
    }
}
