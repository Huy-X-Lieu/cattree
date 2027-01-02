package io.github.huyxlieu.cattree.catalog;

import io.github.huyxlieu.cattree.common.NotFoundException;
import io.github.huyxlieu.cattree.demo.DemoEvent;
import io.github.huyxlieu.cattree.demo.DemoUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

@Service
public class EventService {
    private final EventRepository eventRepository;
    private final Clock clock;

    public EventService(EventRepository eventRepository, Clock clock) {
        this.eventRepository = eventRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<EventSummary> list() {
        Instant now = Instant.now(clock);
        return eventRepository.findByStatusAndEndsAtAfterOrderByStartsAtAsc(
                        EventStatus.PUBLISHED, now)
                .stream()
                .map(event -> EventSummary.from(event, now))
                .toList();
    }

    @Transactional(readOnly = true)
    public EventView get(Long id) {
        Optional<Event> event = eventRepository.findById(id);
        if (event.isEmpty() || event.get().getStatus() != EventStatus.PUBLISHED)
            throw new NotFoundException("EVENT_NOT_FOUND", "Event not found.");
        return EventView.from(event.get(), Instant.now(clock));
    }

}
