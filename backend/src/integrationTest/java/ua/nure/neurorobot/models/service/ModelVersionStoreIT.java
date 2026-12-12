package ua.nure.neurorobot.models.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static ua.nure.neurorobot.models.service.ModelTestData.ACTIONS;
import static ua.nure.neurorobot.models.service.ModelTestData.BASE_KEYS;
import static ua.nure.neurorobot.models.service.ModelTestData.FACTORY;
import static ua.nure.neurorobot.models.service.ModelTestData.VALIDATOR;
import static ua.nure.neurorobot.models.service.ModelTestData.assertCode;
import static ua.nure.neurorobot.models.service.ModelTestData.assertSameParameters;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.models.dto.ModelOrigin;
import ua.nure.neurorobot.models.model.ModelVersion;
import ua.nure.neurorobot.support.AbstractIT;
import ua.nure.neurorobot.support.SessionFixture;

class ModelVersionStoreIT extends AbstractIT {

    private static final Instant CREATED = Instant.parse("2026-12-10T10:00:00.123456Z");
    private static final String SHA = "a".repeat(64);
    private static final String INSERT_ROW = "INSERT INTO model_versions (participant_id, parent_model_id, revision, stage_no, "
            + "origin, architecture, parameters, parameters_sha256) VALUES (?, %s, ?, 1, ?, '{}'::jsonb, '{}'::jsonb, ?) RETURNING id";

    @Autowired
    private ModelVersionStore store;

    @Autowired
    private JdbcTemplate jdbc;

    private SessionFixture fixture;
    private UUID alice;
    private UUID bob;

    @BeforeEach
    void setUp() {
        fixture = SessionFixture.create(jdbc, Instant.now().plus(Duration.ofHours(4)));
        alice = participant("Alice");
        bob = participant("Bobby");
    }

    @AfterEach
    void tearDown() {
        fixture.delete(jdbc);
    }

    private UUID participant(String alias) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO participants (id, session_id, alias, robot_name, join_command_id) VALUES (?, ?, ?, ?, ?)",
                id, fixture.sessionId(), alias, "Robot " + alias, UUID.randomUUID());
        return id;
    }

    private NewModelVersion next(UUID participantId, UUID parent, int revision, ModelOrigin origin, int stage, JsonNode meta) {
        ModelArchitecture architecture = FACTORY.architecture(BASE_KEYS, ACTIONS, List.of(2));
        ModelParameters parameters = FACTORY.initialise(architecture, revision, 0.5);
        return new NewModelVersion(participantId, fixture.sessionId(), parent, revision, stage, origin, architecture,
                parameters, meta);
    }

    private ModelVersion save(UUID participantId, UUID parent, int revision, ModelOrigin origin) {
        NewModelVersion v = next(participantId, parent, revision, origin, 1, ModelMapper.meta(null, null, null));
        return store.save(v, VALIDATOR.computeHash(v.parameters()), CREATED);
    }

    private UUID insertInitial(UUID participantId, int revision) {
        return insertOrphan(participantId, revision, "INITIAL");
    }

    private UUID insertChild(UUID participantId, UUID parent, int revision, String origin) {
        return jdbc.queryForObject(INSERT_ROW.formatted("?"), UUID.class, participantId, parent, revision, origin, SHA);
    }

    private UUID insertOrphan(UUID participantId, int revision, String origin) {
        return jdbc.queryForObject(INSERT_ROW.formatted("NULL"), UUID.class, participantId, revision, origin, SHA);
    }

    @Test
    @DisplayName("T48 a saved version reads back with architecture, parameters, hash, meta.sourceModelId and createdAt")
    void saveAndRequire_roundTrip_keepsEveryColumn() {
        ModelVersion initial = save(alice, null, 1, ModelOrigin.INITIAL);
        NewModelVersion rollback = next(alice, initial.getId(), 2, ModelOrigin.ROLLBACK, 2,
                ModelMapper.meta(initial.getId(), null, null));
        String sha = VALIDATOR.computeHash(rollback.parameters());

        ModelVersion saved = store.save(rollback, sha, CREATED);

        ModelVersion loaded = store.require(alice, saved.getId());
        assertThat(loaded.getParticipantId()).isEqualTo(alice);
        assertThat(loaded.getRevision()).isEqualTo(2);
        assertThat(loaded.getStageNo()).isEqualTo(2);
        assertThat(loaded.getOrigin()).isEqualTo(ModelOrigin.ROLLBACK);
        assertThat(loaded.getParentModelId()).isEqualTo(initial.getId());
        assertThat(loaded.getArchitecture()).usingRecursiveComparison().isEqualTo(rollback.architecture());
        assertSameParameters(loaded.getParameters(), rollback.parameters());
        assertThat(loaded.getParametersSha256()).isEqualTo(sha);
        assertThat(ModelMapper.sourceModelId(loaded.getMeta())).isEqualTo(initial.getId());
        assertThat(loaded.getCreatedAt()).isEqualTo(CREATED);
        assertThat(ModelMapper.sourceModelId(store.require(alice, initial.getId()).getMeta())).isNull();
        // red when the store writes an empty meta: sourceModelId is then null
    }

    @Test
    @DisplayName("T49 a second row with the same (participant, revision) is rejected; the same revision of another participant is accepted")
    void insert_sameParticipantAndRevision_isRejectedByTheUniqueConstraint() {
        insertInitial(alice, 1);

        assertThatThrownBy(() -> insertInitial(alice, 1)).isInstanceOf(DataAccessException.class);
        assertThatCode(() -> insertInitial(bob, 1)).doesNotThrowAnyException();
        // red when UNIQUE (participant_id, revision) is dropped (throwaway branch)
    }

    @Test
    @DisplayName("T50 an UPDATE of model_versions fails and leaves the row as it was")
    void update_anyRow_isRejectedByTheImmutabilityTrigger() {
        UUID id = insertInitial(alice, 1);

        assertThatThrownBy(() -> jdbc.update("UPDATE model_versions SET stage_no = 2 WHERE id = ?", id))
                .isInstanceOf(DataAccessException.class);

        assertThat(jdbc.queryForObject("SELECT stage_no FROM model_versions WHERE id = ?", Integer.class, id)).isEqualTo(1);
        // red when trg_model_versions_immutable is dropped (throwaway branch)
    }

    @Test
    @DisplayName("T51 a non-INITIAL row without a parent and a row whose parent belongs to another participant are rejected")
    void insert_withoutParentOrWithForeignParent_isRejected() {
        UUID aliceInitial = insertInitial(alice, 1);

        assertThatThrownBy(() -> insertOrphan(alice, 2, "ROLLBACK")).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertChild(bob, aliceInitial, 2, "ARCHITECTURE")).isInstanceOf(DataAccessException.class);
        assertThatCode(() -> insertChild(alice, aliceInitial, 2, "ARCHITECTURE")).doesNotThrowAnyException();
        // red when ck_model_initial_has_no_parent or fk_model_parent_same_owner is dropped (throwaway branch)
    }

    @Test
    @DisplayName("T52 five versions with limit 3 give revisions 5, 4, 3 of that participant; count is 5; nextRevision is 1 for none and 6 after five")
    void history_countAndNextRevision_followTheRevisions() {
        ModelVersion previous = save(alice, null, 1, ModelOrigin.INITIAL);
        for (int revision = 2; revision <= 5; revision++) {
            previous = save(alice, previous.getId(), revision, ModelOrigin.ARCHITECTURE);
        }
        save(bob, null, 1, ModelOrigin.INITIAL);

        assertThat(store.history(alice, 3)).extracting(ModelVersion::getRevision).containsExactly(5, 4, 3);
        assertThat(store.history(alice, 3)).extracting(ModelVersion::getParticipantId).containsOnly(alice);
        assertThat(store.history(bob, 3)).extracting(ModelVersion::getRevision).containsExactly(1);
        assertThat(store.count(alice)).isEqualTo(5L);
        assertThat(store.nextRevision(alice)).isEqualTo(6);
        assertThat(store.nextRevision(bob)).isEqualTo(2);
        assertThat(store.nextRevision(UUID.randomUUID())).isEqualTo(1);
        // red when the history is read in ascending order: revisions 1, 2, 3
    }

    @Test
    @DisplayName("T53 find of another participant's id is empty and require gives MODEL_NOT_FOUND")
    void findAndRequire_foreignId_areNotFound() {
        ModelVersion owned = save(alice, null, 1, ModelOrigin.INITIAL);

        assertThat(store.find(bob, owned.getId())).isEmpty();
        assertCode(() -> store.require(bob, owned.getId()), ProblemCode.MODEL_NOT_FOUND);
        assertCode(() -> store.require(alice, UUID.randomUUID()), ProblemCode.MODEL_NOT_FOUND);
        assertThat(store.find(alice, owned.getId())).isPresent();
        // red when the lookup is by id only (findById): bob then finds alice's version
    }

    @Test
    @DisplayName("T62 ownedSensorKeys lists the addedObservationKeys of the participant's own UPGRADE versions once each")
    void ownedSensorKeys_readsOnlyTheOwnUpgradeVersions() {
        ModelVersion initial = save(alice, null, 1, ModelOrigin.INITIAL);
        ModelVersion hazard = saveWithMeta(alice, initial.getId(), 2, ModelOrigin.UPGRADE,
                ModelMapper.meta(null, null, List.of("hazard_ahead")));
        ModelVersion back = saveWithMeta(alice, hazard.getId(), 3, ModelOrigin.ROLLBACK,
                ModelMapper.meta(initial.getId(), null, List.of("goal_left")));
        saveWithMeta(alice, back.getId(), 4, ModelOrigin.UPGRADE,
                ModelMapper.meta(null, null, List.of("hazard_ahead", "bonus_side")));
        ModelVersion bobInitial = save(bob, null, 1, ModelOrigin.INITIAL);

        assertThat(store.ownedSensorKeys(alice)).containsExactlyInAnyOrder("hazard_ahead", "bonus_side");
        assertThat(store.ownedSensorKeys(bob)).isEmpty();
        saveWithMeta(bob, bobInitial.getId(), 2, ModelOrigin.UPGRADE, ModelMapper.meta(null, null, List.of("bonus_side")));
        assertThat(store.ownedSensorKeys(bob)).containsExactly("bonus_side");
        // red when the query ignores the origin (goal_left of the ROLLBACK row appears) or the participant
    }

    private ModelVersion saveWithMeta(UUID participantId, UUID parent, int revision, ModelOrigin origin, JsonNode meta) {
        NewModelVersion v = next(participantId, parent, revision, origin, 2, meta);
        return store.save(v, VALIDATOR.computeHash(v.parameters()), CREATED);
    }
}
