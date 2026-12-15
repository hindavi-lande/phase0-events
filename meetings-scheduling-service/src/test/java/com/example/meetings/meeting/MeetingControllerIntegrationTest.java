package com.example.meetings.meeting;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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
class MeetingControllerIntegrationTest {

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
    void fullCrudLifecycle() throws Exception {
        UUID leadId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        UUID clientId = UUID.randomUUID();

        MvcResult created = mockMvc.perform(post("/api/meetings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(meetingJson(
                                leadId, memberId, clientId,
                                "2026-12-20T10:00:00Z", 45, "SCHEDULED", "Initial sync")))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/meetings/")))
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.leadId").value(leadId.toString()))
                .andExpect(jsonPath("$.memberId").value(memberId.toString()))
                .andExpect(jsonPath("$.clientId").value(clientId.toString()))
                .andExpect(jsonPath("$.scheduledAt").exists())
                .andExpect(jsonPath("$.durationMinutes").value(45))
                .andExpect(jsonPath("$.status").value("SCHEDULED"))
                .andExpect(jsonPath("$.notes").value("Initial sync"))
                .andReturn();

        String id = readId(created);

        mockMvc.perform(get("/api/meetings/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.notes").value("Initial sync"));

        mockMvc.perform(get("/api/meetings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        UUID updatedLeadId = UUID.randomUUID();
        UUID updatedMemberId = UUID.randomUUID();
        UUID updatedClientId = UUID.randomUUID();

        mockMvc.perform(put("/api/meetings/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(meetingJson(
                                updatedLeadId, updatedMemberId, updatedClientId,
                                "2027-01-15T14:30:00Z", 60, "COMPLETED", "Follow up")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.leadId").value(updatedLeadId.toString()))
                .andExpect(jsonPath("$.memberId").value(updatedMemberId.toString()))
                .andExpect(jsonPath("$.clientId").value(updatedClientId.toString()))
                .andExpect(jsonPath("$.durationMinutes").value(60))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.notes").value("Follow up"));

        mockMvc.perform(delete("/api/meetings/{id}", id))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/meetings/{id}", id))
                .andExpect(status().isNotFound());
    }

    @Test
    void listReturnsAllMeetings() throws Exception {
        createMeeting("2026-12-20T10:00:00Z", 30, "SCHEDULED");
        createMeeting("2026-12-21T10:00:00Z", 45, "CANCELLED");

        mockMvc.perform(get("/api/meetings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void nullLeadIdReturns400WithFieldError() throws Exception {
        mockMvc.perform(post("/api/meetings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(meetingJson(
                                null, UUID.randomUUID(), UUID.randomUUID(),
                                "2026-12-20T10:00:00Z", 30, "SCHEDULED", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.leadId").value("leadId is required"));
    }

    @Test
    void nullMemberIdReturns400WithFieldError() throws Exception {
        mockMvc.perform(post("/api/meetings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(meetingJson(
                                UUID.randomUUID(), null, UUID.randomUUID(),
                                "2026-12-20T10:00:00Z", 30, "SCHEDULED", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.memberId").value("memberId is required"));
    }

    @Test
    void nullClientIdReturns400WithFieldError() throws Exception {
        mockMvc.perform(post("/api/meetings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(meetingJson(
                                UUID.randomUUID(), UUID.randomUUID(), null,
                                "2026-12-20T10:00:00Z", 30, "SCHEDULED", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.clientId").value("clientId is required"));
    }

    @Test
    void nullScheduledAtReturns400WithFieldError() throws Exception {
        mockMvc.perform(post("/api/meetings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(meetingJson(
                                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                                null, 30, "SCHEDULED", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.scheduledAt").value("scheduledAt is required"));
    }

    @Test
    void durationBelowOneReturns400WithFieldError() throws Exception {
        mockMvc.perform(post("/api/meetings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(meetingJson(
                                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                                "2026-12-20T10:00:00Z", 0, "SCHEDULED", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.durationMinutes")
                        .value("durationMinutes must be at least 1"));
    }

    @Test
    void nullDurationReturns400WithFieldError() throws Exception {
        mockMvc.perform(post("/api/meetings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(meetingJson(
                                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                                "2026-12-20T10:00:00Z", null, "SCHEDULED", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.durationMinutes")
                        .value("durationMinutes is required"));
    }

    @Test
    void nullStatusReturns400WithFieldError() throws Exception {
        mockMvc.perform(post("/api/meetings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(meetingJson(
                                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                                "2026-12-20T10:00:00Z", 30, null, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.status").value("status is required"));
    }

    @Test
    void unknownStatusReturns400MalformedBody() throws Exception {
        mockMvc.perform(post("/api/meetings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(meetingJson(
                                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                                "2026-12-20T10:00:00Z", 30, "UNKNOWN", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Malformed request body"));
    }

    @Test
    void getUnknownMeetingReturns404() throws Exception {
        mockMvc.perform(get("/api/meetings/{id}", "11111111-1111-1111-1111-111111111111"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value(containsString("Meeting not found")));
    }

    @Test
    void updateUnknownMeetingReturns404() throws Exception {
        mockMvc.perform(put("/api/meetings/{id}", "11111111-1111-1111-1111-111111111111")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(meetingJson(
                                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                                "2026-12-20T10:00:00Z", 30, "SCHEDULED", null)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(containsString("Meeting not found")));
    }

    @Test
    void deleteUnknownMeetingReturns404() throws Exception {
        mockMvc.perform(delete("/api/meetings/{id}", "11111111-1111-1111-1111-111111111111"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(containsString("Meeting not found")));
    }

    private String createMeeting(String scheduledAt, int durationMinutes, String status) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/meetings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(meetingJson(
                                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                                scheduledAt, durationMinutes, status, null)))
                .andExpect(status().isCreated())
                .andReturn();
        return readId(result);
    }

    private String readId(MvcResult result) throws Exception {
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.get("id").asText();
    }

    private String meetingJson(
            UUID leadId,
            UUID memberId,
            UUID clientId,
            String scheduledAt,
            Object durationMinutes,
            String status,
            String notes) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("leadId", leadId == null ? null : leadId.toString());
        body.put("memberId", memberId == null ? null : memberId.toString());
        body.put("clientId", clientId == null ? null : clientId.toString());
        body.put("scheduledAt", scheduledAt);
        body.put("durationMinutes", durationMinutes);
        body.put("status", status);
        body.put("notes", notes);
        return objectMapper.writeValueAsString(body);
    }
}
