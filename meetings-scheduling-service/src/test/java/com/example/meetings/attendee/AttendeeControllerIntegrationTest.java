package com.example.meetings.attendee;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.meetings.meeting.Meeting;
import com.example.meetings.meeting.MeetingRepository;
import com.example.meetings.meeting.MeetingStatus;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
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
class AttendeeControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AttendeeRepository attendeeRepository;

    @Autowired
    private MeetingRepository meetingRepository;

    @BeforeEach
    void clean() {
        attendeeRepository.deleteAll();
        meetingRepository.deleteAll();
    }

    @Test
    void fullCrudLifecycleWithPendingDefault() throws Exception {
        UUID meetingId = createMeeting();
        UUID secondMeetingId = createMeeting();

        MvcResult created = mockMvc.perform(post("/api/attendees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(attendeeJson(
                                meetingId, "MEMBER", "Ada Lovelace", "ada@example.com", null)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/attendees/")))
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.meetingId").value(meetingId.toString()))
                .andExpect(jsonPath("$.attendeeType").value("MEMBER"))
                .andExpect(jsonPath("$.name").value("Ada Lovelace"))
                .andExpect(jsonPath("$.email").value("ada@example.com"))
                .andExpect(jsonPath("$.responseStatus").value("PENDING"))
                .andReturn();

        String id = readId(created);

        mockMvc.perform(get("/api/attendees/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.meetingId").value(meetingId.toString()));

        mockMvc.perform(get("/api/attendees"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(put("/api/attendees/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(attendeeJson(
                                secondMeetingId, "CLIENT_REP", "Grace Hopper",
                                "grace@example.com", "ACCEPTED")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meetingId").value(secondMeetingId.toString()))
                .andExpect(jsonPath("$.attendeeType").value("CLIENT_REP"))
                .andExpect(jsonPath("$.name").value("Grace Hopper"))
                .andExpect(jsonPath("$.email").value("grace@example.com"))
                .andExpect(jsonPath("$.responseStatus").value("ACCEPTED"));

        mockMvc.perform(get("/api/attendees").param("meetingId", secondMeetingId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].meetingId").value(secondMeetingId.toString()));

        mockMvc.perform(delete("/api/attendees/{id}", id))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/attendees/{id}", id))
                .andExpect(status().isNotFound());
    }

    @Test
    void listFiltersByMeetingId() throws Exception {
        UUID firstMeetingId = createMeeting();
        UUID secondMeetingId = createMeeting();

        createAttendee(firstMeetingId, "MEMBER", "Ada Lovelace", "ada@example.com", null);
        createAttendee(firstMeetingId, "CLIENT_REP", "Charles Babbage", "charles@example.com", "ACCEPTED");
        createAttendee(secondMeetingId, "MEMBER", "Grace Hopper", "grace@example.com", "DECLINED");

        mockMvc.perform(get("/api/attendees"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)));

        mockMvc.perform(get("/api/attendees").param("meetingId", firstMeetingId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].meetingId").value(firstMeetingId.toString()))
                .andExpect(jsonPath("$[1].meetingId").value(firstMeetingId.toString()));

        mockMvc.perform(get("/api/attendees").param("meetingId", secondMeetingId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].meetingId").value(secondMeetingId.toString()));
    }

    @Test
    void createWithUnknownMeetingReturns404() throws Exception {
        UUID unknownMeetingId = UUID.randomUUID();

        mockMvc.perform(post("/api/attendees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(attendeeJson(
                                unknownMeetingId, "MEMBER", "Ada Lovelace", "ada@example.com", null)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value(containsString("Meeting not found")));
    }

    @Test
    void updateWithUnknownMeetingReturns404() throws Exception {
        UUID meetingId = createMeeting();
        String id = createAttendee(meetingId, "MEMBER", "Ada Lovelace", "ada@example.com", null);
        UUID unknownMeetingId = UUID.randomUUID();

        mockMvc.perform(put("/api/attendees/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(attendeeJson(
                                unknownMeetingId, "MEMBER", "Ada Lovelace", "ada@example.com", null)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(containsString("Meeting not found")));
    }

    @Test
    void getUnknownAttendeeReturns404() throws Exception {
        mockMvc.perform(get("/api/attendees/{id}", "11111111-1111-1111-1111-111111111111"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(containsString("Attendee not found")));
    }

    @Test
    void updateUnknownAttendeeReturns404() throws Exception {
        UUID meetingId = createMeeting();

        mockMvc.perform(put("/api/attendees/{id}", "11111111-1111-1111-1111-111111111111")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(attendeeJson(
                                meetingId, "MEMBER", "Ada Lovelace", "ada@example.com", null)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(containsString("Attendee not found")));
    }

    @Test
    void deleteUnknownAttendeeReturns404() throws Exception {
        mockMvc.perform(delete("/api/attendees/{id}", "11111111-1111-1111-1111-111111111111"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(containsString("Attendee not found")));
    }

    @Test
    void missingMeetingIdReturns400WithFieldError() throws Exception {
        mockMvc.perform(post("/api/attendees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(attendeeJson(
                                null, "MEMBER", "Ada Lovelace", "ada@example.com", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.meetingId").value("meetingId is required"));
    }

    @Test
    void missingAttendeeTypeReturns400WithFieldError() throws Exception {
        UUID meetingId = createMeeting();

        mockMvc.perform(post("/api/attendees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(attendeeJson(
                                meetingId, null, "Ada Lovelace", "ada@example.com", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.attendeeType").value("attendeeType is required"));
    }

    @Test
    void missingNameReturns400WithFieldError() throws Exception {
        UUID meetingId = createMeeting();

        mockMvc.perform(post("/api/attendees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(attendeeJson(
                                meetingId, "MEMBER", " ", "ada@example.com", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.name").value("name is required"));
    }

    @Test
    void missingEmailReturns400WithFieldError() throws Exception {
        UUID meetingId = createMeeting();

        mockMvc.perform(post("/api/attendees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(attendeeJson(
                                meetingId, "MEMBER", "Ada Lovelace", null, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.email").value("email is required"));
    }

    @Test
    void invalidEmailReturns400WithFieldError() throws Exception {
        UUID meetingId = createMeeting();

        mockMvc.perform(post("/api/attendees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(attendeeJson(
                                meetingId, "MEMBER", "Ada Lovelace", "not-an-email", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.email")
                        .value("email must be a valid email address"));
    }

    @Test
    void unknownAttendeeTypeReturns400MalformedBody() throws Exception {
        UUID meetingId = createMeeting();

        mockMvc.perform(post("/api/attendees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(attendeeJson(
                                meetingId, "UNKNOWN", "Ada Lovelace", "ada@example.com", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Malformed request body"));
    }

    private UUID createMeeting() {
        Meeting meeting = new Meeting(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                Instant.parse("2026-12-20T10:00:00Z"),
                30,
                MeetingStatus.SCHEDULED,
                null);
        return meetingRepository.save(meeting).getId();
    }

    private String createAttendee(
            UUID meetingId,
            String attendeeType,
            String name,
            String email,
            String responseStatus) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/attendees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(attendeeJson(meetingId, attendeeType, name, email, responseStatus)))
                .andExpect(status().isCreated())
                .andReturn();
        return readId(result);
    }

    private String readId(MvcResult result) throws Exception {
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.get("id").asText();
    }

    private String attendeeJson(
            UUID meetingId,
            String attendeeType,
            String name,
            String email,
            String responseStatus) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("meetingId", meetingId == null ? null : meetingId.toString());
        body.put("attendeeType", attendeeType);
        body.put("name", name);
        body.put("email", email);
        if (responseStatus != null) {
            body.put("responseStatus", responseStatus);
        }
        return objectMapper.writeValueAsString(body);
    }
}
