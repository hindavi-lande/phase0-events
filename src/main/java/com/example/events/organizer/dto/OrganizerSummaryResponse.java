package com.example.events.organizer.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record OrganizerSummaryResponse(
        UUID organizerId,
        String organizationName,
        long totalEvents,
        Map<String, Long> statusCounts,
        long totalCapacity,
        long upcomingEvents,
        BigDecimal averageTicketPrice,
        Instant nextEventAt) {
}
