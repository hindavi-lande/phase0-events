package com.example.meetings.attendee;

import com.example.meetings.attendee.dto.AttendeeRequest;
import com.example.meetings.attendee.dto.AttendeeResponse;
import com.example.meetings.common.ResourceNotFoundException;
import com.example.meetings.meeting.Meeting;
import com.example.meetings.meeting.MeetingRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AttendeeService {

    private final AttendeeRepository attendeeRepository;
    private final MeetingRepository meetingRepository;

    public AttendeeService(AttendeeRepository attendeeRepository, MeetingRepository meetingRepository) {
        this.attendeeRepository = attendeeRepository;
        this.meetingRepository = meetingRepository;
    }

    public AttendeeResponse create(AttendeeRequest request) {
        Meeting meeting = findMeetingOrThrow(request.meetingId());

        Attendee attendee = new Attendee(
                meeting,
                request.attendeeType(),
                request.name(),
                request.email(),
                resolveResponseStatus(request.responseStatus()));

        return AttendeeResponse.from(attendeeRepository.save(attendee));
    }

    @Transactional(readOnly = true)
    public AttendeeResponse getById(UUID id) {
        return AttendeeResponse.from(findOrThrow(id));
    }

    @Transactional(readOnly = true)
    public List<AttendeeResponse> list(UUID meetingId) {
        List<Attendee> attendees = meetingId == null
                ? attendeeRepository.findAll()
                : attendeeRepository.findAllByMeeting_Id(meetingId);

        return attendees.stream().map(AttendeeResponse::from).toList();
    }

    public AttendeeResponse update(UUID id, AttendeeRequest request) {
        Attendee attendee = findOrThrow(id);
        Meeting meeting = findMeetingOrThrow(request.meetingId());

        attendee.setMeeting(meeting);
        attendee.setAttendeeType(request.attendeeType());
        attendee.setName(request.name());
        attendee.setEmail(request.email());
        attendee.setResponseStatus(resolveResponseStatus(request.responseStatus()));

        return AttendeeResponse.from(attendeeRepository.save(attendee));
    }

    public void delete(UUID id) {
        attendeeRepository.delete(findOrThrow(id));
    }

    private Attendee findOrThrow(UUID id) {
        return attendeeRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Attendee not found: " + id));
    }

    private Meeting findMeetingOrThrow(UUID meetingId) {
        return meetingRepository
                .findById(meetingId)
                .orElseThrow(() -> new ResourceNotFoundException("Meeting not found: " + meetingId));
    }

    private static AttendeeResponseStatus resolveResponseStatus(AttendeeResponseStatus status) {
        return status == null ? AttendeeResponseStatus.PENDING : status;
    }
}
