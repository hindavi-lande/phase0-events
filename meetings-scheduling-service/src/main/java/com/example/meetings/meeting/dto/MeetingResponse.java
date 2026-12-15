package com.example.meetings.meeting.dto;

import com.example.meetings.meeting.Meeting;
import com.example.meetings.meeting.MeetingStatus;
import java.time.Instant;
import java.util.UUID;

public record MeetingResponse(
        UUID id,
        UUID leadId,
        UUID memberId,
        UUID clientId,
        Instant scheduledAt,
        int durationMinutes,
        MeetingStatus status,
        String notes) {

    public static MeetingResponse from(Meeting meeting) {
        return new MeetingResponse(
                meeting.getId(),
                meeting.getLeadId(),
                meeting.getMemberId(),
                meeting.getClientId(),
                meeting.getScheduledAt(),
                meeting.getDurationMinutes(),
                meeting.getStatus(),
                meeting.getNotes());
    }
}
