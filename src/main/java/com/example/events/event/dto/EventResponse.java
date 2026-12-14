package com.example.events.event.dto;

import com.example.events.event.Event;
import com.example.events.event.EventStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record EventResponse(
        UUID id,
        UUID organizerId,
        String title,
        String venue,
        Instant startsAt,
        int capacity,
        BigDecimal ticketPrice,
        EventStatus status,
        Instant createdAt,
        Instant publishedAt,
        Instant soldOutAt,
        Instant completedAt,
        Instant cancelledAt,
        String cancellationReason) {

    public static EventResponse from(Event event) {
        return new EventResponse(
                event.getId(),
                event.getOrganizer().getId(),
                event.getTitle(),
                event.getVenue(),
                event.getStartsAt(),
                event.getCapacity(),
                event.getTicketPrice(),
                event.getStatus(),
                event.getCreatedAt(),
                event.getPublishedAt(),
                event.getSoldOutAt(),
                event.getCompletedAt(),
                event.getCancelledAt(),
                event.getCancellationReason());
    }
}
