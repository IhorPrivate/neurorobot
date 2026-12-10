package ua.nure.neurorobot.events.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ua.nure.neurorobot.events.model.GameEvent;

/**
 * Database access to {@link GameEvent} (table {@code game_events}). Used only by the service layer of this module;
 * queries use bound parameters only.
 */
public interface GameEventRepository extends JpaRepository<GameEvent, Long> {

    /**
     * Events of a session after a given id, oldest first.
     *
     * @param sessionId the session
     * @param afterId   exclusive lower bound of the id
     * @param page      first page with the wanted size
     * @return at most one page of events
     */
    @Query("select e from GameEvent e where e.sessionId = :sessionId and e.id > :afterId order by e.id asc")
    List<GameEvent> findStream(@Param("sessionId") UUID sessionId, @Param("afterId") long afterId, Pageable page);

    /**
     * Number of events per type in a session.
     *
     * @param sessionId the session
     * @return rows of {@code [String eventType, Long count]}
     */
    @Query("select e.eventType, count(e) from GameEvent e where e.sessionId = :sessionId group by e.eventType")
    List<Object[]> countByType(@Param("sessionId") UUID sessionId);
}
