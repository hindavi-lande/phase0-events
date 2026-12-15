package com.example.meetings.meeting;

import com.example.meetings.attendee.AttendeeRepository;
import com.example.meetings.common.ResourceNotFoundException;
import com.example.meetings.meeting.dto.MeetingRequest;
import com.example.meetings.meeting.dto.MeetingResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class MeetingService {

    private final MeetingRepository meetingRepository;
    private final AttendeeRepository attendeeRepository;

    public MeetingService(MeetingRepository meetingRepository, AttendeeRepository attendeeRepository) {
        this.meetingRepository = meetingRepository;
        this.attendeeRepository = attendeeRepository;
    }

    public MeetingResponse create(MeetingRequest request) {
        Meeting meeting = new Meeting(
                request.leadId(),
                request.memberId(),
                request.clientId(),
                request.scheduledAt(),
                request.durationMinutes(),
                request.status(),
                request.notes());

        return MeetingResponse.from(meetingRepository.save(meeting));
    }

    @Transactional(readOnly = true)
    public MeetingResponse getById(UUID id) {
        return MeetingResponse.from(findOrThrow(id));
    }

    @Transactional(readOnly = true)
    public List<MeetingResponse> list() {
        return meetingRepository.findAll().stream().map(MeetingResponse::from).toList();
    }

    public MeetingResponse update(UUID id, MeetingRequest request) {
        Meeting meeting = findOrThrow(id);

        meeting.setLeadId(request.leadId());
        meeting.setMemberId(request.memberId());
        meeting.setClientId(request.clientId());
        meeting.setScheduledAt(request.scheduledAt());
        meeting.setDurationMinutes(request.durationMinutes());
        meeting.setStatus(request.status());
        meeting.setNotes(request.notes());

        return MeetingResponse.from(meetingRepository.save(meeting));
    }

    public void delete(UUID id) {
        Meeting meeting = findOrThrow(id);
        attendeeRepository.deleteAllByMeetingId(id);
        meetingRepository.delete(meeting);
    }

    private Meeting findOrThrow(UUID id) {
        return meetingRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Meeting not found: " + id));
    }
}
