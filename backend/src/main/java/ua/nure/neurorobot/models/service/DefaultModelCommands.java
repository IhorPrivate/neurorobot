package ua.nure.neurorobot.models.service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.ai.ModelFactory;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.models.dto.ModelDto;
import ua.nure.neurorobot.models.dto.ModelOrigin;
import ua.nure.neurorobot.models.model.ModelVersion;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.participants.service.PlayerContext;
import ua.nure.neurorobot.worlds.sdk.ActionKey;
import ua.nure.neurorobot.worlds.sdk.ArchitectureSpec;
import ua.nure.neurorobot.worlds.sdk.ObservationKey;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/**
 * Model changes made for other modules (a training result, a sensor upgrade). Must run inside a transaction of the
 * caller; neither method refuses on the version limit, so a paid result is never lost.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class DefaultModelCommands implements ModelCommands {

    private final ModelVersionStore store;
    private final ModelVersionAppender appender;
    private final ParticipantDirectory directory;
    private final WorldRules rules;
    private final ModelFactory factory;

    /**
     * @param store     persistence of versions
     * @param appender  stores and announces the version
     * @param directory source of the state version, the stage and the pointer
     * @param rules     world rules
     * @param factory   model construction
     */
    public DefaultModelCommands(
            ModelVersionStore store,
            ModelVersionAppender appender,
            ParticipantDirectory directory,
            WorldRules rules,
            ModelFactory factory) {
        this.store = store;
        this.appender = appender;
        this.directory = directory;
        this.rules = rules;
        this.factory = factory;
    }

    /**
     * {@inheritDoc}
     *
     * @throws IllegalArgumentException when the parameters do not fit the current architecture, are not finite or exceed the clip
     */
    @Override
    public ModelDto appendTrained(UUID participantId, UUID trainingJobId, ModelParameters parameters) {
        PlayerContext ctx = directory.context(participantId);
        ModelVersion current = store.require(participantId, ctx.currentModelId());
        WorldManifest manifest = rules.manifest(ctx.worldKey(), ctx.worldVersion());
        NewModelVersion next = new NewModelVersion(
                participantId,
                ctx.sessionId(),
                current.getId(),
                store.nextRevision(participantId),
                stage(ctx, manifest),
                ModelOrigin.TRAINED,
                current.getArchitecture(),
                parameters,
                ModelMapper.meta(null, trainingJobId, null));
        ModelVersion saved =
                appender.append(next, manifest.trainingDefaults().parameterClip(), ctx.stateVersion() + 1);
        return ModelMapper.toDto(saved);
    }

    /**
     * {@inheritDoc}
     *
     * @throws IllegalArgumentException when a key is not an observation key of the world
     */
    @Override
    public ModelDto extendObservations(UUID participantId, List<String> addedObservationKeys) {
        PlayerContext ctx = directory.context(participantId);
        WorldManifest manifest = rules.manifest(ctx.worldKey(), ctx.worldVersion());
        List<String> known = manifest.observations().stream().map(ObservationKey::key).toList();
        for (String key : addedObservationKeys) {
            if (!known.contains(key)) {
                throw new IllegalArgumentException("Unknown observation key: " + key);
            }
        }
        ModelVersion current = store.require(participantId, ctx.currentModelId());
        ModelArchitecture before = current.getArchitecture();
        List<String> ownedKeys = before.observationKeys();
        List<String> owned = new ArrayList<>(store.ownedSensorKeys(participantId));
        owned.addAll(addedObservationKeys);
        List<String> newKeys = OwnedInputs.keys(manifest.observations(), ownedKeys, owned);
        List<String> added = newKeys.stream().filter(k -> !ownedKeys.contains(k)).toList();
        if (added.isEmpty()) {
            return ModelMapper.toDto(current);
        }
        List<String> actionKeys = manifest.actions().stream().map(ActionKey::key).toList();
        List<Integer> hidden = ModelMapper.hiddenLayerSizes(before);
        ModelArchitecture after = factory.architecture(newKeys, actionKeys, hidden);
        ModelParameters extended = factory.extendInputs(before, current.getParameters(), after);
        int stage = stage(ctx, manifest);
        rules.validateArchitecture(ctx.worldKey(), ctx.worldVersion(), new ArchitectureSpec(newKeys, hidden), stage);
        NewModelVersion next = new NewModelVersion(
                participantId,
                ctx.sessionId(),
                current.getId(),
                store.nextRevision(participantId),
                stage,
                ModelOrigin.UPGRADE,
                after,
                extended,
                ModelMapper.meta(null, null, added));
        ModelVersion saved =
                appender.append(next, manifest.trainingDefaults().parameterClip(), ctx.stateVersion() + 1);
        return ModelMapper.toDto(saved);
    }

    /** The participant's stage, bounded to the levels of the world. */
    private static int stage(PlayerContext ctx, WorldManifest manifest) {
        return Math.clamp(ctx.activity().stage(), 1, manifest.levels().size());
    }
}
