package com.example.events.event;

import static org.hamcrest.Matchers.nullValue;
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
import java.time.Duration;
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

    private static final Instant FUTURE = Instant.parse("2999-05-20T09:00:00Z");
    private static final Instant PAST = Instant.now().minus(Duration.ofDays(1));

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
    void newDraftEventHasNullAuditFields() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");

        mockMvc.perform(post("/api/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(
                                organizerId, "Spring Tech Conference", "Grand Hall, London",
                                FUTURE, 500, "99.00", "DRAFT")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.publishedAt").value(nullValue()))
                .andExpect(jsonPath("$.soldOutAt").value(nullValue()))
                .andExpect(jsonPath("$.completedAt").value(nullValue()))
                .andExpect(jsonPath("$.cancelledAt").value(nullValue()))
                .andExpect(jsonPath("$.cancellationReason").value(nullValue()));
    }

    @Test
    void publishDraftEventRecordsPublishedAt() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = createEvent(organizerId, "Spring Tech Conference", "Grand Hall, London", FUTURE, 500, "99.00");

        mockMvc.perform(post("/api/events/{id}/publish", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.publishedAt").exists())
                .andExpect(jsonPath("$.soldOutAt").value(nullValue()))
                .andExpect(jsonPath("$.completedAt").value(nullValue()))
                .andExpect(jsonPath("$.cancelledAt").value(nullValue()))
                .andExpect(jsonPath("$.cancellationReason").value(nullValue()));
    }

    @Test
    void cancelDraftEventRecordsCancelledAtAndReason() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = createEvent(organizerId, "Spring Tech Conference", "Grand Hall, London", FUTURE, 500, "99.00");

        mockMvc.perform(post("/api/events/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Venue unavailable\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.publishedAt").value(nullValue()))
                .andExpect(jsonPath("$.soldOutAt").value(nullValue()))
                .andExpect(jsonPath("$.completedAt").value(nullValue()))
                .andExpect(jsonPath("$.cancelledAt").exists())
                .andExpect(jsonPath("$.cancellationReason").value("Venue unavailable"));
    }

    @Test
    void sellOutPublishedEventRecordsSoldOutAt() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = createEvent(organizerId, "Spring Tech Conference", "Grand Hall, London", FUTURE, 500, "99.00");
        publishEvent(id);

        mockMvc.perform(post("/api/events/{id}/sell-out", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SOLD_OUT"))
                .andExpect(jsonPath("$.soldOutAt").exists())
                .andExpect(jsonPath("$.completedAt").value(nullValue()))
                .andExpect(jsonPath("$.cancelledAt").value(nullValue()))
                .andExpect(jsonPath("$.cancellationReason").value(nullValue()));
    }

    @Test
    void cancelPublishedEventRecordsCancelledAt() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = createEvent(organizerId, "Spring Tech Conference", "Grand Hall, London", FUTURE, 500, "99.00");
        publishEvent(id);

        mockMvc.perform(post("/api/events/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Venue unavailable\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledAt").exists())
                .andExpect(jsonPath("$.cancellationReason").value("Venue unavailable"));
    }

    @Test
    void completePublishedEventRecordsCompletedAt() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = persistEvent(
                organizerId, "Spring Tech Conference", "Grand Hall, London",
                PAST, 500, new BigDecimal("99.00"), EventStatus.PUBLISHED);

        mockMvc.perform(post("/api/events/{id}/complete", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.completedAt").exists())
                .andExpect(jsonPath("$.soldOutAt").value(nullValue()))
                .andExpect(jsonPath("$.cancelledAt").value(nullValue()));
    }

    @Test
    void cancelSoldOutEventRecordsCancelledAt() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = persistEvent(
                organizerId, "Spring Tech Conference", "Grand Hall, London",
                FUTURE, 500, new BigDecimal("99.00"), EventStatus.SOLD_OUT);

        mockMvc.perform(post("/api/events/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Venue unavailable\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledAt").exists())
                .andExpect(jsonPath("$.cancellationReason").value("Venue unavailable"));
    }

    @Test
    void completeSoldOutEventRecordsCompletedAt() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = persistEvent(
                organizerId, "Spring Tech Conference", "Grand Hall, London",
                PAST, 500, new BigDecimal("99.00"), EventStatus.SOLD_OUT);

        mockMvc.perform(post("/api/events/{id}/complete", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.completedAt").exists());
    }

    @Test
    void cancelledEventIsTerminal() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = persistEvent(
                organizerId, "Spring Tech Conference", "Grand Hall, London",
                FUTURE, 500, new BigDecimal("99.00"), EventStatus.CANCELLED);

        mockMvc.perform(post("/api/events/{id}/publish", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Event status cannot change from CANCELLED to PUBLISHED"));

        mockMvc.perform(post("/api/events/{id}/sell-out", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Event status cannot change from CANCELLED to SOLD_OUT"));

        mockMvc.perform(post("/api/events/{id}/complete", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Event status cannot change from CANCELLED to COMPLETED"));

        mockMvc.perform(post("/api/events/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Venue unavailable\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Event status cannot change from CANCELLED to CANCELLED"));
    }

    @Test
    void completedEventIsTerminal() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = persistEvent(
                organizerId, "Spring Tech Conference", "Grand Hall, London",
                PAST, 500, new BigDecimal("99.00"), EventStatus.COMPLETED);

        mockMvc.perform(post("/api/events/{id}/publish", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Event status cannot change from COMPLETED to PUBLISHED"));

        mockMvc.perform(post("/api/events/{id}/sell-out", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Event status cannot change from COMPLETED to SOLD_OUT"));

        mockMvc.perform(post("/api/events/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Venue unavailable\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Event status cannot change from COMPLETED to CANCELLED"));
    }

    @Test
    void publishRequiresStartsAtAtLeast24HoursInTheFuture() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = createEvent(
                organizerId, "Spring Tech Conference", "Grand Hall, London",
                Instant.now().plus(Duration.ofHours(23)), 500, "99.00");

        mockMvc.perform(post("/api/events/{id}/publish", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message")
                        .value("Event must start at least 24 hours in the future to be published"));

        mockMvc.perform(post("/api/events/{id}/publish", id))
                .andExpect(status().isConflict());
    }

    @Test
    void publishRejectsBlankTitle() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = persistEvent(
                organizerId, " ", "Grand Hall, London",
                FUTURE, 500, new BigDecimal("99.00"), EventStatus.DRAFT);

        mockMvc.perform(post("/api/events/{id}/publish", id))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.title").value("title is required"));
    }

    @Test
    void publishRejectsBlankVenue() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = persistEvent(
                organizerId, "Spring Tech Conference", " ",
                FUTURE, 500, new BigDecimal("99.00"), EventStatus.DRAFT);

        mockMvc.perform(post("/api/events/{id}/publish", id))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.venue").value("venue is required"));
    }

    @Test
    void publishRejectsNonPositiveCapacity() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = persistEvent(
                organizerId, "Spring Tech Conference", "Grand Hall, London",
                FUTURE, 0, new BigDecimal("99.00"), EventStatus.DRAFT);

        mockMvc.perform(post("/api/events/{id}/publish", id))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.capacity").value("capacity must be at least 1"));
    }

    @Test
    void publishRejectsNegativeTicketPrice() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = persistEvent(
                organizerId, "Spring Tech Conference", "Grand Hall, London",
                FUTURE, 500, new BigDecimal("-1.00"), EventStatus.DRAFT);

        mockMvc.perform(post("/api/events/{id}/publish", id))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.ticketPrice")
                        .value("ticketPrice must not be negative"));
    }

    @Test
    void cancelRequiresReason() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = createEvent(organizerId, "Spring Tech Conference", "Grand Hall, London", FUTURE, 500, "99.00");

        mockMvc.perform(post("/api/events/{id}/cancel", id))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.reason").value("reason is required"));

        mockMvc.perform(post("/api/events/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.reason").value("reason is required"));

        mockMvc.perform(post("/api/events/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":null}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.reason").value("reason is required"));

        mockMvc.perform(post("/api/events/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.reason").value("reason is required"));
    }

    @Test
    void cancelRejectsReasonLongerThan200Characters() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = createEvent(organizerId, "Spring Tech Conference", "Grand Hall, London", FUTURE, 500, "99.00");
        String tooLong = "a".repeat(201);

        mockMvc.perform(post("/api/events/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"" + tooLong + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.reason")
                        .value("reason must be at most 200 characters"));
    }

    @Test
    void cancelAccepts200CharacterReason() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = createEvent(organizerId, "Spring Tech Conference", "Grand Hall, London", FUTURE, 500, "99.00");
        String reason = "a".repeat(200);

        mockMvc.perform(post("/api/events/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"" + reason + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancellationReason").value(reason));
    }

    @Test
    void sellOutRejectsDraftEvent() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = createEvent(organizerId, "Spring Tech Conference", "Grand Hall, London", FUTURE, 500, "99.00");

        mockMvc.perform(post("/api/events/{id}/sell-out", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Event status cannot change from DRAFT to SOLD_OUT"));
    }

    @Test
    void completeRejectsDraftEvent() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = createEvent(organizerId, "Spring Tech Conference", "Grand Hall, London", FUTURE, 500, "99.00");

        mockMvc.perform(post("/api/events/{id}/complete", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Event status cannot change from DRAFT to COMPLETED"));
    }

    @Test
    void completeRejectsEventThatHasNotStarted() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = createEvent(organizerId, "Spring Tech Conference", "Grand Hall, London", FUTURE, 500, "99.00");
        publishEvent(id);

        mockMvc.perform(post("/api/events/{id}/complete", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Event has not started yet"));

        mockMvc.perform(post("/api/events/{id}/sell-out", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SOLD_OUT"));
    }

    @Test
    void updateCannotChangeStatus() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = createEvent(organizerId, "Spring Tech Conference", "Grand Hall, London", FUTURE, 500, "99.00");

        mockMvc.perform(put("/api/events/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(
                                organizerId, "Spring Tech Conference", "Grand Hall, London",
                                FUTURE, 500, "99.00", "PUBLISHED")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Event status can only change through lifecycle endpoints"));
    }

    @Test
    void cancelledEventCannotBeEdited() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = persistEvent(
                organizerId, "Spring Tech Conference", "Grand Hall, London",
                FUTURE, 500, new BigDecimal("99.00"), EventStatus.CANCELLED);

        mockMvc.perform(put("/api/events/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(
                                organizerId, "Spring Tech Conference", "Grand Hall, London",
                                FUTURE, 500, "99.00", "CANCELLED")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Event is immutable in status CANCELLED"));
    }

    @Test
    void completedEventCannotBeEdited() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = persistEvent(
                organizerId, "Spring Tech Conference", "Grand Hall, London",
                PAST, 500, new BigDecimal("99.00"), EventStatus.COMPLETED);

        mockMvc.perform(put("/api/events/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(
                                organizerId, "Spring Tech Conference", "Grand Hall, London",
                                FUTURE, 500, "99.00", "COMPLETED")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Event is immutable in status COMPLETED"));
    }

    @Test
    void deleteGuardsFollowStatus() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");

        String published = persistEvent(
                organizerId, "Published", "Grand Hall, London",
                FUTURE, 500, new BigDecimal("99.00"), EventStatus.PUBLISHED);
        mockMvc.perform(delete("/api/events/{id}", published))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Event cannot be deleted in status PUBLISHED"));

        String soldOut = persistEvent(
                organizerId, "Sold Out", "Grand Hall, London",
                FUTURE, 500, new BigDecimal("99.00"), EventStatus.SOLD_OUT);
        mockMvc.perform(delete("/api/events/{id}", soldOut))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Event cannot be deleted in status SOLD_OUT"));

        String completed = persistEvent(
                organizerId, "Completed", "Grand Hall, London",
                PAST, 500, new BigDecimal("99.00"), EventStatus.COMPLETED);
        mockMvc.perform(delete("/api/events/{id}", completed))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Event cannot be deleted in status COMPLETED"));

        String draft = persistEvent(
                organizerId, "Draft", "Grand Hall, London",
                FUTURE, 500, new BigDecimal("99.00"), EventStatus.DRAFT);
        mockMvc.perform(delete("/api/events/{id}", draft))
                .andExpect(status().isNoContent());

        String cancelled = persistEvent(
                organizerId, "Cancelled", "Grand Hall, London",
                FUTURE, 500, new BigDecimal("99.00"), EventStatus.CANCELLED);
        mockMvc.perform(delete("/api/events/{id}", cancelled))
                .andExpect(status().isNoContent());
    }

    @Test
    void lifecycleEndpointsReturn404ForUnknownId() throws Exception {
        UUID unknown = UUID.fromString("11111111-1111-1111-1111-111111111111");
        String message = "Event not found: " + unknown;

        mockMvc.perform(post("/api/events/{id}/publish", unknown))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(message));

        mockMvc.perform(post("/api/events/{id}/cancel", unknown)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Venue unavailable\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(message));

        mockMvc.perform(post("/api/events/{id}/sell-out", unknown))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(message));

        mockMvc.perform(post("/api/events/{id}/complete", unknown))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(message));
    }

    private UUID persistOrganizer(String email) {
        Organizer organizer = new Organizer(
                "Ada",
                "Lovelace",
                email,
                "+44 20 7946 0958",
                "Analytical Engines Ltd",
                OrganizerStatus.ACTIVE);
        return organizerRepository.save(organizer).getId();
    }

    private String createEvent(
            UUID organizerId,
            String title,
            String venue,
            Instant startsAt,
            int capacity,
            String ticketPrice) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(
                                organizerId, title, venue, startsAt, capacity, ticketPrice, "DRAFT")))
                .andExpect(status().isCreated())
                .andReturn();
        return readId(result);
    }

    private void publishEvent(String id) throws Exception {
        mockMvc.perform(post("/api/events/{id}/publish", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));
    }

    private String persistEvent(
            UUID organizerId,
            String title,
            String venue,
            Instant startsAt,
            int capacity,
            BigDecimal ticketPrice,
            EventStatus status) {
        Organizer organizer = organizerRepository.findById(organizerId).orElseThrow();
        Event event = new Event(organizer, title, venue, startsAt, capacity, ticketPrice, status);
        return eventRepository.save(event).getId().toString();
    }

    private String readId(MvcResult result) throws Exception {
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.get("id").asText();
    }

    private static String eventJson(
            UUID organizerId,
            String title,
            String venue,
            Instant startsAt,
            int capacity,
            String ticketPrice,
            String status) {
        return """
                {
                  "organizerId": "%s",
                  "title": "%s",
                  "venue": "%s",
                  "startsAt": "%s",
                  "capacity": %d,
                  "ticketPrice": %s,
                  "status": "%s"
                }
                """.formatted(organizerId, title, venue, startsAt, capacity, ticketPrice, status);
    }
}
