package com.example.events;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.events.event.EventController;
import com.example.events.organizer.OrganizerController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class EventsApplicationTests {

    @Autowired
    private OrganizerController organizerController;

    @Autowired
    private EventController eventController;

    @Test
    void contextLoadsWithBothSlices() {
        assertThat(organizerController).isNotNull();
        assertThat(eventController).isNotNull();
    }
}
