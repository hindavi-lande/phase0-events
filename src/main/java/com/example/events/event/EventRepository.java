package com.example.events.event;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EventRepository extends JpaRepository<Event, UUID> {

    List<Event> findAllByOrganizer_Id(UUID organizerId);

    boolean existsByOrganizer_Id(UUID organizerId);

    @Query("""
            select e from Event e
            where (:organizerId is null or e.organizer.id = :organizerId)
              and (:status is null or e.status = :status)
              and (:fromInstant is null or e.startsAt >= :fromInstant)
              and (:toInstant is null or e.startsAt <= :toInstant)
            order by e.startsAt asc, e.id asc
            """)
    List<Event> search(
            @Param("organizerId") UUID organizerId,
            @Param("status") EventStatus status,
            @Param("fromInstant") Instant fromInstant,
            @Param("toInstant") Instant toInstant);
}
