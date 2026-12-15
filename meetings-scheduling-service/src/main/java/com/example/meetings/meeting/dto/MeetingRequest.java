package com.example.meetings.meeting.dto;

import com.example.meetings.meeting.MeetingStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.UUID;

public record MeetingRequest(
        @NotNull(message = "leadId is required")
        UUID leadId,

        @NotNull(message = "memberId is required")
        UUID memberId,

        @NotNull(message = "clientId is required")
        UUID clientId,

        @NotNull(message = "scheduledAt is required")
        Instant scheduledAt,

        @NotNull(message = "durationMinutes is required")
        @Min(value = 1, message = "durationMinutes must be at least 1")
        Integer durationMinutes,

        @NotNull(message = "status is required")
        MeetingStatus status,

        String notes) {
}
