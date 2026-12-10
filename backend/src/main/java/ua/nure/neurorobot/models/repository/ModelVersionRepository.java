package ua.nure.neurorobot.models.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import ua.nure.neurorobot.models.model.ModelVersion;

/**
 * Database access to {@link ModelVersion} (table {@code model_versions}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/08-models}.
 */
public interface ModelVersionRepository extends JpaRepository<ModelVersion, UUID> {
}
