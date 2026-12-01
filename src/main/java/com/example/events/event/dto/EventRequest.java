package com.example.events.event.dto;

import com.example.events.event.EventStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record EventRequest(
        @NotNull(message = "organizerId is required")
        UUID organizerId,

        @NotBlank(message = "title is required")
        @Size(max = 200, message = "title must be at most 200 characters")
        String title,

        @NotBlank(message = "venue is required")
        @Size(max = 200, message = "venue must be at most 200 characters")
        String venue,

        @NotNull(message = "startsAt is required")
        @Future(message = "startsAt must be in the future")
        Instant startsAt,

        @NotNull(message = "capacity is required")
        @Min(value = 1, message = "capacity must be at least 1")
        @Max(value = 100000, message = "capacity must be at most 100000")
        Integer capacity,

        @NotNull(message = "ticketPrice is required")
        @DecimalMin(value = "0.00", message = "ticketPrice must not be negative")
        @Digits(integer = 17, fraction = 2, message = "ticketPrice must have at most 2 decimals")
        BigDecimal ticketPrice,

        @NotNull(message = "status is required")
        EventStatus status) {
}
