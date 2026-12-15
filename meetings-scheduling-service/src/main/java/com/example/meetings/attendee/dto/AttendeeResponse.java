package com.example.meetings.attendee.dto;

import com.example.meetings.attendee.Attendee;
import com.example.meetings.attendee.AttendeeResponseStatus;
import com.example.meetings.attendee.AttendeeType;
import java.util.UUID;

public record AttendeeResponse(
        UUID id,
        UUID meetingId,
        AttendeeType attendeeType,
        String name,
        String email,
        AttendeeResponseStatus responseStatus) {

    public static AttendeeResponse from(Attendee attendee) {
        return new AttendeeResponse(
                attendee.getId(),
                attendee.getMeeting().getId(),
                attendee.getAttendeeType(),
                attendee.getName(),
                attendee.getEmail(),
                attendee.getResponseStatus());
    }
}
