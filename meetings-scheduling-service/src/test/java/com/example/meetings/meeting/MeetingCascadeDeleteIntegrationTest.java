package com.example.meetings.meeting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.meetings.attendee.AttendeeRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MeetingCascadeDeleteIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MeetingRepository meetingRepository;

    @Autowired
    private AttendeeRepository attendeeRepository;

    @BeforeEach
    void clean() {
        attendeeRepository.deleteAll();
        meetingRepository.deleteAll();
    }

    @Test
    void deletingMeetingCascadesToAttendees() throws Exception {
        String meetingId = createMeeting();
        String firstAttendeeId = createAttendee(meetingId, "Ada Lovelace", "ada@example.com");
        String secondAttendeeId = createAttendee(meetingId, "Grace Hopper", "grace@example.com");

        assertThat(meetingRepository.count()).isEqualTo(1);
        assertThat(attendeeRepository.count()).isEqualTo(2);

        mockMvc.perform(delete("/api/meetings/{id}", meetingId))
                .andExpect(status().isNoContent());

        assertThat(meetingRepository.count()).isZero();
        assertThat(attendeeRepository.count()).isZero();

        mockMvc.perform(get("/api/attendees/{id}", firstAttendeeId))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/attendees/{id}", secondAttendeeId))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/meetings/{id}", meetingId))
                .andExpect(status().isNotFound());
    }

    private String createMeeting() throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("leadId", UUID.randomUUID().toString());
        body.put("memberId", UUID.randomUUID().toString());
        body.put("clientId", UUID.randomUUID().toString());
        body.put("scheduledAt", "2026-12-20T10:00:00Z");
        body.put("durationMinutes", 30);
        body.put("status", "SCHEDULED");

        MvcResult result = mockMvc.perform(post("/api/meetings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return readId(result);
    }

    private String createAttendee(String meetingId, String name, String email) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("meetingId", meetingId);
        body.put("attendeeType", "MEMBER");
        body.put("name", name);
        body.put("email", email);

        MvcResult result = mockMvc.perform(post("/api/attendees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return readId(result);
    }

    private String readId(MvcResult result) throws Exception {
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.get("id").asText();
    }
}
