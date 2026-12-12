package ua.nure.neurorobot.models.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ua.nure.neurorobot.models.dto.ModelOrigin;
import ua.nure.neurorobot.models.model.ModelVersion;

/**
 * Database access to {@link ModelVersion} (table {@code model_versions}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/08-models}.
 */
public interface ModelVersionRepository extends JpaRepository<ModelVersion, UUID> {

    /** A version, only when it belongs to the participant. */
    Optional<ModelVersion> findByIdAndParticipantId(UUID id, UUID participantId);

    /** Versions of the participant, newest revision first. */
    List<ModelVersion> findByParticipantIdOrderByRevisionDesc(UUID participantId, Limit limit);

    /** Number of versions of the participant. */
    long countByParticipantId(UUID participantId);

    /** Highest revision of the participant, 0 when there is none. */
    @Query("select coalesce(max(m.revision), 0) from ModelVersion m where m.participantId = :participantId")
    int maxRevision(@Param("participantId") UUID participantId);

    /** Versions of the participant with the given origin (UPGRADE rows name the bought sensors). */
    List<ModelVersion> findByParticipantIdAndOrigin(UUID participantId, ModelOrigin origin);
}
