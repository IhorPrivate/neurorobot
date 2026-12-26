package ua.nure.neurorobot.models.service;

import java.util.List;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.ai.ModelFactory;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.events.api.ParticipantJoined;
import ua.nure.neurorobot.models.dto.ModelOrigin;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionWorld;
import ua.nure.neurorobot.worlds.sdk.ActionKey;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.TrainingDefaults;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/** Creates the INITIAL model of a participant in the join transaction. */
@Component
class ModelJoinListener {

    private final SessionQuery sessions;
    private final WorldRules rules;
    private final ModelFactory factory;
    private final ModelVersionAppender appender;

    /**
     * @param sessions source of the world of the session
     * @param rules    manifest and levels
     * @param factory  model construction
     * @param appender stores and announces the version
     */
    ModelJoinListener(SessionQuery sessions, WorldRules rules, ModelFactory factory, ModelVersionAppender appender) {
        this.sessions = sessions;
        this.rules = rules;
        this.factory = factory;
        this.appender = appender;
    }

    /** Builds revision 1 from the level's base inputs and default hidden layers; no {@code model.updated}. */
    @EventListener
    @Order(40)
    void onParticipantJoined(ParticipantJoined event) {
        SessionWorld world = sessions.world(event.sessionId());
        WorldManifest manifest = rules.manifest(world.worldKey(), world.worldVersion());
        int stage = Math.clamp(event.sessionStage(), 1, manifest.levels().size());
        LevelDefinition level = rules.level(world.worldKey(), world.worldVersion(), stage);
        TrainingDefaults defaults = manifest.trainingDefaults();
        List<String> actionKeys = manifest.actions().stream().map(ActionKey::key).toList();
        ModelArchitecture architecture =
                factory.architecture(level.baseObservationKeys(), actionKeys, level.defaultArchitecture());
        ModelParameters parameters = factory.initialise(
                architecture, ModelSeeds.forRevision(event.participantId(), 1), defaults.initWeightRange());
        appender.append(
                new NewModelVersion(
                        event.participantId(),
                        event.sessionId(),
                        null,
                        1,
                        stage,
                        ModelOrigin.INITIAL,
                        architecture,
                        parameters,
                        ModelMapper.meta(null, null, null)),
                defaults.parameterClip(),
                0L);
    }
}
