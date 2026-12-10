package ua.nure.neurorobot.events.service;

import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import ua.nure.neurorobot.events.api.DomainEvent;

/**
 * Stores every {@link DomainEvent} in the journal (architecture section b.4): synchronous, in the publisher's
 * transaction, after every other listener, and it only inserts.
 */
@Component
public class EventJournalListener {

    private final EventService eventService;

    /**
     * @param eventService the journal
     */
    public EventJournalListener(EventService eventService) {
        this.eventService = eventService;
    }

    /**
     * Appends the event to {@code game_events}.
     *
     * @param event any event of the catalogue {@code events.api}
     */
    @EventListener
    @Order(Ordered.LOWEST_PRECEDENCE)
    public void onDomainEvent(DomainEvent event) {
        eventService.append(event);
    }
}
