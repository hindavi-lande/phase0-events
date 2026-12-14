package com.example.events.event.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CancelEventRequest(
        @NotBlank(message = "reason is required")
        @Size(max = 200, message = "reason must be at most 200 characters")
        String reason) {
}
