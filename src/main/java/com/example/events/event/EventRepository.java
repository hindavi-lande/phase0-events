package com.example.events.event;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EventRepository
        extends JpaRepository<Event, UUID>, JpaSpecificationExecutor<Event> {

    List<Event> findAllByOrganizer_Id(UUID organizerId);

    boolean existsByOrganizer_Id(UUID organizerId);

    /**
     * Per-status totals for one organizer: {@code [status, count, sum(capacity),
     * sum(ticketPrice)]}. Statuses with no events are absent from the result.
     */
    @Query("""
            select e.status, count(e), sum(e.capacity), sum(e.ticketPrice)
            from Event e
            where e.organizer.id = :organizerId
            group by e.status
            """)
    List<Object[]> summarizeByStatus(@Param("organizerId") UUID organizerId);

    /**
     * Upcoming events for one organizer: a single row of {@code [count, min(startsAt)]}. The
     * count is 0 and the minimum is null when no future matching event exists.
     */
    @Query("""
            select count(e), min(e.startsAt)
            from Event e
            where e.organizer.id = :organizerId
              and e.status in :statuses
              and e.startsAt > :now
            """)
    List<Object[]> summarizeUpcoming(
            @Param("organizerId") UUID organizerId,
            @Param("statuses") Collection<EventStatus> statuses,
            @Param("now") Instant now);
}
