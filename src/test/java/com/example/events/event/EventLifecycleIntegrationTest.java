package com.example.events.event;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.events.organizer.Organizer;
import com.example.events.organizer.OrganizerRepository;
import com.example.events.organizer.OrganizerStatus;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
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
class EventLifecycleIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OrganizerRepository organizerRepository;

    @Autowired
    private EventRepository eventRepository;

    @BeforeEach
    void clean() {
        eventRepository.deleteAll();
        organizerRepository.deleteAll();
    }

    @Test
    void publishFromDraftRecordsPublishedAt() throws Exception {
        String id = createEvent("DRAFT", Instant.now().plusSeconds(48 * 3600));

        mockMvc.perform(post("/api/events/{id}/publish", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.publishedAt").exists());
    }

    @Test
    void publishingNonDraftReturnsConflict() throws Exception {
        String id = createEvent("PUBLISHED", Instant.now().plusSeconds(48 * 3600));

        mockMvc.perform(post("/api/events/{id}/publish", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Event status cannot change from PUBLISHED to PUBLISHED"));
    }

    @Test
    void publishingWithin24HoursReturnsConflict() throws Exception {
        String id = createEvent("DRAFT", Instant.now().plusSeconds(3600));

        mockMvc.perform(post("/api/events/{id}/publish", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Event must start at least 24 hours in the future to be published"));
    }

    @Test
    void cancelFromPublishedRecordsReasonAndTimestamp() throws Exception {
        String id = createEvent("PUBLISHED", Instant.now().plusSeconds(48 * 3600));

        mockMvc.perform(post("/api/events/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Venue unavailable\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancellationReason").value("Venue unavailable"))
                .andExpect(jsonPath("$.cancelledAt").exists());
    }

    @Test
    void cancelFromSoldOutIsLegal() throws Exception {
        String id = createEvent("SOLD_OUT", Instant.now().plusSeconds(48 * 3600));

        mockMvc.perform(post("/api/events/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Cancelled\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void cancelWithoutReasonReturnsFieldError() throws Exception {
        String id = createEvent("PUBLISHED", Instant.now().plusSeconds(48 * 3600));

        mockMvc.perform(post("/api/events/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.reason").value("reason is required"));
    }

    @Test
    void cancelWithTooLongReasonReturnsFieldError() throws Exception {
        String id = createEvent("PUBLISHED", Instant.now().plusSeconds(48 * 3600));
        String reason = "x".repeat(201);

        mockMvc.perform(post("/api/events/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"" + reason + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.reason").exists());
    }

    @Test
    void sellOutFromPublishedRecordsTimestamp() throws Exception {
        String id = createEvent("PUBLISHED", Instant.now().plusSeconds(48 * 3600));

        mockMvc.perform(post("/api/events/{id}/sell-out", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SOLD_OUT"))
                .andExpect(jsonPath("$.soldOutAt").exists());
    }

    @Test
    void sellOutFromDraftReturnsConflict() throws Exception {
        String id = createEvent("DRAFT", Instant.now().plusSeconds(48 * 3600));

        mockMvc.perform(post("/api/events/{id}/sell-out", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Event status cannot change from DRAFT to SOLD_OUT"));
    }

    @Test
    void completeFromPublishedInPastRecordsTimestamp() throws Exception {
        String id = createEvent("PUBLISHED", Instant.now().minusSeconds(3600));

        mockMvc.perform(post("/api/events/{id}/complete", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.completedAt").exists());
    }

    @Test
    void completeFromSoldOutInPastIsLegal() throws Exception {
        String id = createEvent("SOLD_OUT", Instant.now().minusSeconds(3600));

        mockMvc.perform(post("/api/events/{id}/complete", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    @Test
    void completeBeforeStartReturnsConflict() throws Exception {
        String id = createEvent("PUBLISHED", Instant.now().plusSeconds(3600));

        mockMvc.perform(post("/api/events/{id}/complete", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Event has not started yet"));
    }

    @Test
    void terminalStatesRejectAllTransitions() throws Exception {
        String cancelled = createEvent("CANCELLED", Instant.now().minusSeconds(3600));
        String completed = createEvent("COMPLETED", Instant.now().minusSeconds(3600));

        for (String id : new String[] {cancelled, completed}) {
            mockMvc.perform(post("/api/events/{id}/publish", id))
                    .andExpect(status().isConflict());
            mockMvc.perform(post("/api/events/{id}/cancel", id)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"reason\":\"Nope\"}"))
                    .andExpect(status().isConflict());
            mockMvc.perform(post("/api/events/{id}/sell-out", id))
                    .andExpect(status().isConflict());
            mockMvc.perform(post("/api/events/{id}/complete", id))
                    .andExpect(status().isConflict());
        }
    }

    @Test
    void updateCannotChangeStatus() throws Exception {
        UUID organizerId = persistOrganizer();
        String id = createEvent("DRAFT", Instant.now().plusSeconds(48 * 3600));

        mockMvc.perform(put("/api/events/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(organizerId, "Updated", "PUBLISHED")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Event status can only change through lifecycle endpoints"));
    }

    @Test
    void terminalEventsAreImmutable() throws Exception {
        UUID organizerId = persistOrganizer();
        String id = createEvent("CANCELLED", Instant.now().plusSeconds(48 * 3600));

        mockMvc.perform(put("/api/events/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(organizerId, "Updated", "CANCELLED")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Event is immutable in status CANCELLED"));
    }

    @Test
    void deleteGuardsByStatus() throws Exception {
        String draft = createEvent("DRAFT", Instant.now().plusSeconds(48 * 3600));
        mockMvc.perform(delete("/api/events/{id}", draft))
                .andExpect(status().isNoContent());

        String cancelled = createEvent("CANCELLED", Instant.now().plusSeconds(48 * 3600));
        mockMvc.perform(delete("/api/events/{id}", cancelled))
                .andExpect(status().isNoContent());

        for (String status : new String[] {"PUBLISHED", "SOLD_OUT", "COMPLETED"}) {
            String id = createEvent(status, Instant.now().plusSeconds(48 * 3600));
            mockMvc.perform(delete("/api/events/{id}", id))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message")
                            .value("Event cannot be deleted in status " + status));
        }
    }

    @Test
    void lifecycleEndpointsReturn404ForUnknownId() throws Exception {
        String unknown = "11111111-1111-1111-1111-111111111111";

        mockMvc.perform(post("/api/events/{id}/publish", unknown))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(containsString("Event not found")));
        mockMvc.perform(post("/api/events/{id}/sell-out", unknown))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/events/{id}/complete", unknown))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/events/{id}/cancel", unknown)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Gone\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void publishValidatesEventFields() throws Exception {
        Organizer organizer = organizerRepository.save(new Organizer(
                "Ada", "Lovelace", "ada@example.com", "+44 20 7946 0958",
                "Analytical Engines Ltd", OrganizerStatus.ACTIVE));
        Event event = new Event(
                organizer, "", "Grand Hall", Instant.now().plusSeconds(48 * 3600),
                0, new BigDecimal("-1.00"), EventStatus.DRAFT);
        String id = eventRepository.save(event).getId().toString();

        mockMvc.perform(post("/api/events/{id}/publish", id))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.title").exists())
                .andExpect(jsonPath("$.fieldErrors.capacity").exists())
                .andExpect(jsonPath("$.fieldErrors.ticketPrice").exists());
    }

    private UUID persistOrganizer() {
        Organizer organizer = new Organizer(
                "Ada", "Lovelace", "ada@example.com", "+44 20 7946 0958",
                "Analytical Engines Ltd", OrganizerStatus.ACTIVE);
        return organizerRepository.save(organizer).getId();
    }

    private String createEvent(String status, Instant startsAt) throws Exception {
        UUID organizerId = organizerRepository.findAll().stream()
                .findFirst()
                .map(Organizer::getId)
                .orElseGet(this::persistOrganizer);
        Organizer organizer = organizerRepository.findById(organizerId).orElseThrow();
        Event event = new Event(
                organizer, "Spring Tech Conference", "Grand Hall, London", startsAt,
                500, new BigDecimal("99.00"), EventStatus.valueOf(status));
        return eventRepository.save(event).getId().toString();
    }

    private static String eventJson(UUID organizerId, String title, String status) {
        return """
                {
                  "organizerId": "%s",
                  "title": "%s",
                  "venue": "Grand Hall, London",
                  "startsAt": "2999-05-20T09:00:00Z",
                  "capacity": 500,
                  "ticketPrice": 99.00,
                  "status": "%s"
                }
                """.formatted(organizerId, title, status);
    }
}
