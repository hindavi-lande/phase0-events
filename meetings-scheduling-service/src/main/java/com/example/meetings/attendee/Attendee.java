package com.example.meetings.attendee;

import com.example.meetings.meeting.Meeting;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(name = "attendees")
public class Attendee {

    @Id
    @GeneratedValue
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "meeting_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Meeting meeting;

    @Enumerated(EnumType.STRING)
    @Column(name = "attendee_type", nullable = false, length = 20)
    private AttendeeType attendeeType;

    @Column(name = "name", nullable = false, length = 200)
    private String name;

    @Column(name = "email", nullable = false, length = 320)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(name = "response_status", nullable = false, length = 20)
    private AttendeeResponseStatus responseStatus;

    protected Attendee() {
        // required by JPA
    }

    public Attendee(
            Meeting meeting,
            AttendeeType attendeeType,
            String name,
            String email,
            AttendeeResponseStatus responseStatus) {
        this.meeting = meeting;
        this.attendeeType = attendeeType;
        this.name = name;
        this.email = email;
        this.responseStatus = responseStatus == null ? AttendeeResponseStatus.PENDING : responseStatus;
    }

    public UUID getId() {
        return id;
    }

    public Meeting getMeeting() {
        return meeting;
    }

    public void setMeeting(Meeting meeting) {
        this.meeting = meeting;
    }

    public AttendeeType getAttendeeType() {
        return attendeeType;
    }

    public void setAttendeeType(AttendeeType attendeeType) {
        this.attendeeType = attendeeType;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public AttendeeResponseStatus getResponseStatus() {
        return responseStatus;
    }

    public void setResponseStatus(AttendeeResponseStatus responseStatus) {
        this.responseStatus = responseStatus;
    }
}
