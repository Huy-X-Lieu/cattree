package io.github.huyxlieu.cattree.catalog;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface EventRepository extends JpaRepository<Event, Long> {
    List<Event> findByStatusAndEndsAtAfterOrderByStartsAtAsc(EventStatus status, Instant now);
}
