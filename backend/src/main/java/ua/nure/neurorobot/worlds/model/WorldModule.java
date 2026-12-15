package ua.nure.neurorobot.worlds.model;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/**
 * One installed, immutable version of a thematic world; written only by the world registry at startup.
 * Table {@code world_modules} of {@code V1__init.sql}; the mapping is proved by Hibernate {@code validate} at start-up.
 * Columns that the SQL fills by default ({@code now()}) are set by the owning service from the application clock.
 * Never leaves the service layer of this module. Owner: {@code feature/03-game-core-robotics}.
 */
@Entity
@Table(name = "world_modules")
public class WorldModule {

    @EmbeddedId
    private WorldModuleId id;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "manifest", nullable = false)
    private WorldManifest manifest;

    @Column(name = "content_sha256", nullable = false, length = 64)
    private String contentSha256;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** For JPA and for the owning service, which fills the fields through the setters. */
    public WorldModule() {
    }

    public WorldModuleId getId() {
        return id;
    }

    public void setId(WorldModuleId id) {
        this.id = id;
    }

    public WorldManifest getManifest() {
        return manifest;
    }

    public void setManifest(WorldManifest manifest) {
        this.manifest = manifest;
    }

    public String getContentSha256() {
        return contentSha256;
    }

    public void setContentSha256(String contentSha256) {
        this.contentSha256 = contentSha256;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
