package ua.nure.neurorobot.worlds.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;

/** Primary key of {@link WorldModule} (table {@code world_modules}). */
@Embeddable
public class WorldModuleId implements Serializable {

    private static final long serialVersionUID = 1L;

    @Column(name = "world_key", nullable = false, updatable = false, length = 64)
    private String worldKey;

    @Column(name = "world_version", nullable = false, updatable = false, length = 32)
    private String worldVersion;

    /** For JPA. */
    protected WorldModuleId() {
    }

    /**
     * @param worldKey column {@code world_key}
     * @param worldVersion column {@code world_version}
     */
    public WorldModuleId(String worldKey, String worldVersion) {
        this.worldKey = worldKey;
        this.worldVersion = worldVersion;
    }

    public String getWorldKey() {
        return worldKey;
    }

    public String getWorldVersion() {
        return worldVersion;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof WorldModuleId that)) {
            return false;
        }
        return Objects.equals(worldKey, that.worldKey) && Objects.equals(worldVersion, that.worldVersion);
    }

    @Override
    public int hashCode() {
        return Objects.hash(worldKey, worldVersion);
    }
}
