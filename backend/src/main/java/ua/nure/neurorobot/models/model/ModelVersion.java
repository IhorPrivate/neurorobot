package ua.nure.neurorobot.models.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import tools.jackson.databind.JsonNode;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.models.dto.ModelOrigin;

/**
 * Immutable snapshot of architecture and parameters; every change makes a new revision.
 * Table {@code model_versions} of {@code V1__init.sql}; the mapping is proved by Hibernate {@code validate} at start-up.
 * Columns that the SQL fills by default ({@code now()}) are set by the owning service from the application clock.
 * Never leaves the service layer of this module. Owner: {@code feature/08-models}.
 */
@Entity
@Table(name = "model_versions")
@Immutable
public class ModelVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "participant_id", nullable = false)
    private UUID participantId;

    @Column(name = "parent_model_id")
    private UUID parentModelId;

    @Column(name = "revision", nullable = false)
    private int revision;

    @Column(name = "stage_no", nullable = false)
    private int stageNo;

    @Enumerated(EnumType.STRING)
    @Column(name = "origin", nullable = false, length = 24)
    private ModelOrigin origin;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "architecture", nullable = false)
    private ModelArchitecture architecture;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "parameters", nullable = false)
    private ModelParameters parameters;

    @Column(name = "parameters_sha256", nullable = false, length = 64)
    private String parametersSha256;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "meta", nullable = false)
    private JsonNode meta;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** For JPA and for the owning service, which fills the fields through the setters. */
    public ModelVersion() {
    }

    public UUID getId() {
        return id;
    }

    public UUID getParticipantId() {
        return participantId;
    }

    public void setParticipantId(UUID participantId) {
        this.participantId = participantId;
    }

    public UUID getParentModelId() {
        return parentModelId;
    }

    public void setParentModelId(UUID parentModelId) {
        this.parentModelId = parentModelId;
    }

    public int getRevision() {
        return revision;
    }

    public void setRevision(int revision) {
        this.revision = revision;
    }

    public int getStageNo() {
        return stageNo;
    }

    public void setStageNo(int stageNo) {
        this.stageNo = stageNo;
    }

    public ModelOrigin getOrigin() {
        return origin;
    }

    public void setOrigin(ModelOrigin origin) {
        this.origin = origin;
    }

    public ModelArchitecture getArchitecture() {
        return architecture;
    }

    public void setArchitecture(ModelArchitecture architecture) {
        this.architecture = architecture;
    }

    public ModelParameters getParameters() {
        return parameters;
    }

    public void setParameters(ModelParameters parameters) {
        this.parameters = parameters;
    }

    public String getParametersSha256() {
        return parametersSha256;
    }

    public void setParametersSha256(String parametersSha256) {
        this.parametersSha256 = parametersSha256;
    }

    public JsonNode getMeta() {
        return meta;
    }

    public void setMeta(JsonNode meta) {
        this.meta = meta;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
