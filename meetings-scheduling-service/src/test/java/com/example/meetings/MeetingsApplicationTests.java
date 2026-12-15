package com.example.meetings;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.meetings.attendee.AttendeeController;
import com.example.meetings.meeting.MeetingController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class MeetingsApplicationTests {

    @Autowired
    private MeetingController meetingController;

    @Autowired
    private AttendeeController attendeeController;

    @Test
    void contextLoadsWithBothControllers() {
        assertThat(meetingController).isNotNull();
        assertThat(attendeeController).isNotNull();
    }
}
