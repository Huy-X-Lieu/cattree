package io.github.huyxlieu.cattree.catalog;

import io.github.huyxlieu.cattree.common.Ids;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;


@RestController
public class EventController {

    private final EventService eventService;

    public EventController(EventService eventService) {
        this.eventService = eventService;
    }

    @GetMapping("/api/events")
    public List<EventSummary> getAllPublishedEvents() {
        return eventService.list();
    }

    @GetMapping("/api/events/{id}")
    public ResponseEntity<EventView> getEventById(@PathVariable String id) {
        EventView eView = eventService.get(Ids.parseStringIdToLong(id));
        return ResponseEntity.ok(eView);
    }


}
