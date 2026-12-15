package com.example.meetings.meeting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.meetings.attendee.AttendeeRepository;
import com.example.meetings.common.ResourceNotFoundException;
import com.example.meetings.meeting.dto.MeetingRequest;
import com.example.meetings.meeting.dto.MeetingResponse;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class MeetingServiceTest {

    @Mock
    private MeetingRepository meetingRepository;

    @Mock
    private AttendeeRepository attendeeRepository;

    @InjectMocks
    private MeetingService meetingService;

    @Test
    void createMapsRequestFieldsAndSaves() {
        UUID id = UUID.randomUUID();
        UUID leadId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        UUID clientId = UUID.randomUUID();
        Instant scheduledAt = Instant.parse("2026-12-20T10:00:00Z");

        MeetingRequest request = new MeetingRequest(
                leadId, memberId, clientId, scheduledAt, 45, MeetingStatus.SCHEDULED, "Kickoff");

        when(meetingRepository.save(any(Meeting.class))).thenAnswer(invocation -> {
            Meeting saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", id);
            return saved;
        });

        MeetingResponse response = meetingService.create(request);

        assertThat(response.id()).isEqualTo(id);
        assertThat(response.leadId()).isEqualTo(leadId);
        assertThat(response.memberId()).isEqualTo(memberId);
        assertThat(response.clientId()).isEqualTo(clientId);
        assertThat(response.scheduledAt()).isEqualTo(scheduledAt);
        assertThat(response.durationMinutes()).isEqualTo(45);
        assertThat(response.status()).isEqualTo(MeetingStatus.SCHEDULED);
        assertThat(response.notes()).isEqualTo("Kickoff");
        verify(meetingRepository).save(any(Meeting.class));
    }

    @Test
    void getByIdReturnsMeeting() {
        UUID id = UUID.randomUUID();
        Meeting meeting = newMeeting(id);

        when(meetingRepository.findById(id)).thenReturn(Optional.of(meeting));

        MeetingResponse response = meetingService.getById(id);

        assertThat(response.id()).isEqualTo(id);
        assertThat(response.status()).isEqualTo(MeetingStatus.SCHEDULED);
    }

    @Test
    void getByIdUnknownThrowsNotFound() {
        UUID id = UUID.randomUUID();
        when(meetingRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> meetingService.getById(id))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Meeting not found");
    }

    @Test
    void listReturnsAllMeetings() {
        Meeting first = newMeeting(UUID.randomUUID());
        Meeting second = newMeeting(UUID.randomUUID());
        when(meetingRepository.findAll()).thenReturn(List.of(first, second));

        List<MeetingResponse> responses = meetingService.list();

        assertThat(responses).hasSize(2);
        assertThat(responses).extracting(MeetingResponse::id)
                .containsExactly(first.getId(), second.getId());
    }

    @Test
    void updateReplacesAllFields() {
        UUID id = UUID.randomUUID();
        Meeting meeting = newMeeting(id);
        UUID newLeadId = UUID.randomUUID();
        UUID newMemberId = UUID.randomUUID();
        UUID newClientId = UUID.randomUUID();
        Instant newScheduledAt = Instant.parse("2027-01-15T14:30:00Z");
        MeetingRequest request = new MeetingRequest(
                newLeadId, newMemberId, newClientId, newScheduledAt, 90, MeetingStatus.COMPLETED, "Done");

        when(meetingRepository.findById(id)).thenReturn(Optional.of(meeting));
        when(meetingRepository.save(any(Meeting.class))).thenAnswer(invocation -> invocation.getArgument(0));

        MeetingResponse response = meetingService.update(id, request);

        assertThat(response.leadId()).isEqualTo(newLeadId);
        assertThat(response.memberId()).isEqualTo(newMemberId);
        assertThat(response.clientId()).isEqualTo(newClientId);
        assertThat(response.scheduledAt()).isEqualTo(newScheduledAt);
        assertThat(response.durationMinutes()).isEqualTo(90);
        assertThat(response.status()).isEqualTo(MeetingStatus.COMPLETED);
        assertThat(response.notes()).isEqualTo("Done");
        verify(meetingRepository).save(meeting);
    }

    @Test
    void updateUnknownThrowsNotFound() {
        UUID id = UUID.randomUUID();
        MeetingRequest request = new MeetingRequest(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                Instant.parse("2027-01-15T14:30:00Z"), 30, MeetingStatus.SCHEDULED, null);
        when(meetingRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> meetingService.update(id, request))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Meeting not found");

        verify(meetingRepository, never()).save(any(Meeting.class));
    }

    @Test
    void deleteDeletesAttendeesBeforeMeeting() {
        UUID id = UUID.randomUUID();
        Meeting meeting = newMeeting(id);
        when(meetingRepository.findById(id)).thenReturn(Optional.of(meeting));

        meetingService.delete(id);

        InOrder order = inOrder(attendeeRepository, meetingRepository);
        order.verify(attendeeRepository).deleteAllByMeetingId(id);
        order.verify(meetingRepository).delete(meeting);
    }

    @Test
    void deleteUnknownThrowsNotFoundWithoutDeletingChildren() {
        UUID id = UUID.randomUUID();
        when(meetingRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> meetingService.delete(id))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Meeting not found");

        verify(attendeeRepository, never()).deleteAllByMeetingId(any());
        verify(meetingRepository, never()).delete(any(Meeting.class));
    }

    private static Meeting newMeeting(UUID id) {
        Meeting meeting = new Meeting(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                Instant.parse("2026-12-20T10:00:00Z"),
                30,
                MeetingStatus.SCHEDULED,
                "Initial");
        ReflectionTestUtils.setField(meeting, "id", id);
        return meeting;
    }
}
