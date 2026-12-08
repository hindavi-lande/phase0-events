package com.example.events.organizer.dto;

import com.example.events.event.EventStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * One-call portfolio view for an organizer. {@code statusCounts} always carries every
 * {@link EventStatus} key, in enum order, with zero for statuses the organizer has not used.
 */
public record OrganizerSummaryResponse(
        UUID organizerId,
        String organizationName,
        long totalEvents,
        Map<EventStatus, Long> statusCounts,
        long totalCapacity,
        long upcomingEvents,
        BigDecimal averageTicketPrice,
        Instant nextEventAt) {
}
