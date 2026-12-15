package com.example.meetings.attendee.dto;

import com.example.meetings.attendee.AttendeeResponseStatus;
import com.example.meetings.attendee.AttendeeType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record AttendeeRequest(
        @NotNull(message = "meetingId is required")
        UUID meetingId,

        @NotNull(message = "attendeeType is required")
        AttendeeType attendeeType,

        @NotBlank(message = "name is required")
        @Size(max = 200, message = "name must be at most 200 characters")
        String name,

        @NotBlank(message = "email is required")
        @Email(message = "email must be a valid email address")
        @Size(max = 320, message = "email must be at most 320 characters")
        String email,

        AttendeeResponseStatus responseStatus) {
}
