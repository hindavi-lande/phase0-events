package com.example.meetings.attendee;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.meetings.attendee.dto.AttendeeRequest;
import com.example.meetings.attendee.dto.AttendeeResponse;
import com.example.meetings.common.ResourceNotFoundException;
import com.example.meetings.meeting.Meeting;
import com.example.meetings.meeting.MeetingRepository;
import com.example.meetings.meeting.MeetingStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AttendeeServiceTest {

    @Mock
    private AttendeeRepository attendeeRepository;

    @Mock
    private MeetingRepository meetingRepository;

    @InjectMocks
    private AttendeeService attendeeService;

    @Test
    void createDefaultsResponseStatusToPendingWhenNull() {
        UUID meetingId = UUID.randomUUID();
        UUID attendeeId = UUID.randomUUID();
        Meeting meeting = newMeeting(meetingId);
        AttendeeRequest request = new AttendeeRequest(
                meetingId, AttendeeType.MEMBER, "Ada Lovelace", "ada@example.com", null);

        when(meetingRepository.findById(meetingId)).thenReturn(Optional.of(meeting));
        when(attendeeRepository.save(any(Attendee.class))).thenAnswer(invocation -> {
            Attendee saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", attendeeId);
            return saved;
        });

        AttendeeResponse response = attendeeService.create(request);

        assertThat(response.id()).isEqualTo(attendeeId);
        assertThat(response.meetingId()).isEqualTo(meetingId);
        assertThat(response.attendeeType()).isEqualTo(AttendeeType.MEMBER);
        assertThat(response.name()).isEqualTo("Ada Lovelace");
        assertThat(response.email()).isEqualTo("ada@example.com");
        assertThat(response.responseStatus()).isEqualTo(AttendeeResponseStatus.PENDING);
        verify(attendeeRepository).save(any(Attendee.class));
    }

    @Test
    void createKeepsExplicitResponseStatus() {
        UUID meetingId = UUID.randomUUID();
        Meeting meeting = newMeeting(meetingId);
        AttendeeRequest request = new AttendeeRequest(
                meetingId, AttendeeType.CLIENT_REP, "Grace Hopper", "grace@example.com",
                AttendeeResponseStatus.DECLINED);

        when(meetingRepository.findById(meetingId)).thenReturn(Optional.of(meeting));
        when(attendeeRepository.save(any(Attendee.class))).thenAnswer(invocation -> {
            Attendee saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", UUID.randomUUID());
            return saved;
        });

        AttendeeResponse response = attendeeService.create(request);

        assertThat(response.responseStatus()).isEqualTo(AttendeeResponseStatus.DECLINED);
        assertThat(response.attendeeType()).isEqualTo(AttendeeType.CLIENT_REP);
    }

    @Test
    void createWithUnknownMeetingThrowsNotFound() {
        UUID meetingId = UUID.randomUUID();
        AttendeeRequest request = new AttendeeRequest(
                meetingId, AttendeeType.MEMBER, "Ada Lovelace", "ada@example.com", null);
        when(meetingRepository.findById(meetingId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> attendeeService.create(request))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Meeting not found");

        verify(attendeeRepository, never()).save(any(Attendee.class));
    }

    @Test
    void getByIdReturnsAttendee() {
        UUID meetingId = UUID.randomUUID();
        UUID attendeeId = UUID.randomUUID();
        Attendee attendee = newAttendee(attendeeId, newMeeting(meetingId),
                AttendeeResponseStatus.ACCEPTED);

        when(attendeeRepository.findById(attendeeId)).thenReturn(Optional.of(attendee));

        AttendeeResponse response = attendeeService.getById(attendeeId);

        assertThat(response.id()).isEqualTo(attendeeId);
        assertThat(response.meetingId()).isEqualTo(meetingId);
        assertThat(response.responseStatus()).isEqualTo(AttendeeResponseStatus.ACCEPTED);
    }

    @Test
    void getByIdUnknownThrowsNotFound() {
        UUID attendeeId = UUID.randomUUID();
        when(attendeeRepository.findById(attendeeId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> attendeeService.getById(attendeeId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Attendee not found");
    }

    @Test
    void listReturnsAllAndFiltersByMeetingId() {
        UUID firstMeetingId = UUID.randomUUID();
        UUID secondMeetingId = UUID.randomUUID();
        Attendee first = newAttendee(UUID.randomUUID(), newMeeting(firstMeetingId),
                AttendeeResponseStatus.PENDING);
        Attendee second = newAttendee(UUID.randomUUID(), newMeeting(secondMeetingId),
                AttendeeResponseStatus.ACCEPTED);

        when(attendeeRepository.findAll()).thenReturn(List.of(first, second));
        when(attendeeRepository.findAllByMeeting_Id(firstMeetingId)).thenReturn(List.of(first));

        List<AttendeeResponse> all = attendeeService.list(null);
        List<AttendeeResponse> filtered = attendeeService.list(firstMeetingId);

        assertThat(all).hasSize(2);
        assertThat(filtered).hasSize(1);
        assertThat(filtered.get(0).meetingId()).isEqualTo(firstMeetingId);
        verify(attendeeRepository).findAll();
        verify(attendeeRepository).findAllByMeeting_Id(firstMeetingId);
    }

    @Test
    void updateReplacesAllFields() {
        UUID attendeeId = UUID.randomUUID();
        UUID oldMeetingId = UUID.randomUUID();
        UUID newMeetingId = UUID.randomUUID();
        Attendee attendee = newAttendee(attendeeId, newMeeting(oldMeetingId),
                AttendeeResponseStatus.PENDING);
        Meeting newMeeting = newMeeting(newMeetingId);
        AttendeeRequest request = new AttendeeRequest(
                newMeetingId, AttendeeType.CLIENT_REP, "Grace Hopper", "grace@example.com",
                AttendeeResponseStatus.ACCEPTED);

        when(attendeeRepository.findById(attendeeId)).thenReturn(Optional.of(attendee));
        when(meetingRepository.findById(newMeetingId)).thenReturn(Optional.of(newMeeting));
        when(attendeeRepository.save(any(Attendee.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AttendeeResponse response = attendeeService.update(attendeeId, request);

        assertThat(response.meetingId()).isEqualTo(newMeetingId);
        assertThat(response.attendeeType()).isEqualTo(AttendeeType.CLIENT_REP);
        assertThat(response.name()).isEqualTo("Grace Hopper");
        assertThat(response.email()).isEqualTo("grace@example.com");
        assertThat(response.responseStatus()).isEqualTo(AttendeeResponseStatus.ACCEPTED);
        verify(attendeeRepository).save(attendee);
    }

    @Test
    void updateDefaultsResponseStatusToPendingWhenNull() {
        UUID attendeeId = UUID.randomUUID();
        UUID meetingId = UUID.randomUUID();
        Attendee attendee = newAttendee(attendeeId, newMeeting(meetingId),
                AttendeeResponseStatus.ACCEPTED);
        Meeting meeting = newMeeting(meetingId);
        AttendeeRequest request = new AttendeeRequest(
                meetingId, AttendeeType.MEMBER, "Ada Lovelace", "ada@example.com", null);

        when(attendeeRepository.findById(attendeeId)).thenReturn(Optional.of(attendee));
        when(meetingRepository.findById(meetingId)).thenReturn(Optional.of(meeting));
        when(attendeeRepository.save(any(Attendee.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AttendeeResponse response = attendeeService.update(attendeeId, request);

        assertThat(response.responseStatus()).isEqualTo(AttendeeResponseStatus.PENDING);
    }

    @Test
    void updateWithUnknownMeetingThrowsNotFound() {
        UUID attendeeId = UUID.randomUUID();
        UUID meetingId = UUID.randomUUID();
        UUID unknownMeetingId = UUID.randomUUID();
        Attendee attendee = newAttendee(attendeeId, newMeeting(meetingId),
                AttendeeResponseStatus.ACCEPTED);
        AttendeeRequest request = new AttendeeRequest(
                unknownMeetingId, AttendeeType.MEMBER, "Ada Lovelace", "ada@example.com", null);

        when(attendeeRepository.findById(attendeeId)).thenReturn(Optional.of(attendee));
        when(meetingRepository.findById(unknownMeetingId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> attendeeService.update(attendeeId, request))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Meeting not found");

        verify(attendeeRepository, never()).save(any(Attendee.class));
    }

    @Test
    void updateWithUnknownAttendeeThrowsNotFound() {
        UUID attendeeId = UUID.randomUUID();
        UUID meetingId = UUID.randomUUID();
        AttendeeRequest request = new AttendeeRequest(
                meetingId, AttendeeType.MEMBER, "Ada Lovelace", "ada@example.com", null);
        when(attendeeRepository.findById(attendeeId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> attendeeService.update(attendeeId, request))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Attendee not found");

        verify(meetingRepository, never()).findById(any());
        verify(attendeeRepository, never()).save(any(Attendee.class));
    }

    @Test
    void deleteRemovesAttendee() {
        UUID attendeeId = UUID.randomUUID();
        Attendee attendee = newAttendee(attendeeId, newMeeting(UUID.randomUUID()),
                AttendeeResponseStatus.PENDING);
        when(attendeeRepository.findById(attendeeId)).thenReturn(Optional.of(attendee));

        attendeeService.delete(attendeeId);

        verify(attendeeRepository).delete(attendee);
    }

    @Test
    void deleteUnknownThrowsNotFound() {
        UUID attendeeId = UUID.randomUUID();
        when(attendeeRepository.findById(attendeeId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> attendeeService.delete(attendeeId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Attendee not found");

        verify(attendeeRepository, never()).delete(any(Attendee.class));
    }

    private static Meeting newMeeting(UUID id) {
        Meeting meeting = new Meeting(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                Instant.parse("2026-12-20T10:00:00Z"),
                30,
                MeetingStatus.SCHEDULED,
                null);
        ReflectionTestUtils.setField(meeting, "id", id);
        return meeting;
    }

    private static Attendee newAttendee(
            UUID id, Meeting meeting, AttendeeResponseStatus responseStatus) {
        Attendee attendee = new Attendee(
                meeting,
                AttendeeType.MEMBER,
                "Ada Lovelace",
                "ada@example.com",
                responseStatus);
        ReflectionTestUtils.setField(attendee, "id", id);
        return attendee;
    }
}
