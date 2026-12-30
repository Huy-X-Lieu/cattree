package io.github.huyxlieu.cattree.catalog;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.NoSuchElementException;

@RestController
public class EventController {

    private final EventService eventService;

    public EventController(EventService eventService){
        this.eventService = eventService;
    }

    @GetMapping("/api/events")
    public List<EventSummary> getAllPublishedEvents(){
        return eventService.list();
    }

    @GetMapping("/api/events/{id}")
    public ResponseEntity<EventView> getEventById(@PathVariable Long id){
        try {
            EventView eView = eventService.get(id);
            return ResponseEntity.ok(eView);
        }catch(NoSuchElementException _){
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }

    }
}
