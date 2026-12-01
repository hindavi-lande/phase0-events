package com.example.events.event;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import java.time.temporal.ChronoUnit;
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

    private static final String UNKNOWN_ID = "11111111-1111-1111-1111-111111111111";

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
    void legalTransitionsSucceedThroughTheEndpoints() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");

        // DRAFT -> PUBLISHED
        String draftToPublished = createEvent(organizerId, "Draft to published");
        mockMvc.perform(post("/api/events/{id}/publish", draftToPublished))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(draftToPublished))
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.publishedAt").isNotEmpty())
                .andExpect(jsonPath("$.soldOutAt").value(nullValue()));

        // DRAFT -> CANCELLED
        String draftToCancelled = createEvent(organizerId, "Draft to cancelled");
        mockMvc.perform(post("/api/events/{id}/cancel", draftToCancelled)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cancelJson("Venue unavailable")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledAt").isNotEmpty())
                .andExpect(jsonPath("$.cancellationReason").value("Venue unavailable"));

        // PUBLISHED -> SOLD_OUT
        String publishedToSoldOut = createEvent(organizerId, "Published to sold out");
        publish(publishedToSoldOut);
        mockMvc.perform(post("/api/events/{id}/sell-out", publishedToSoldOut))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SOLD_OUT"))
                .andExpect(jsonPath("$.soldOutAt").isNotEmpty());

        // PUBLISHED -> CANCELLED
        String publishedToCancelled = createEvent(organizerId, "Published to cancelled");
        publish(publishedToCancelled);
        mockMvc.perform(post("/api/events/{id}/cancel", publishedToCancelled)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cancelJson("Organizer withdrew")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledAt").isNotEmpty());

        // PUBLISHED -> COMPLETED
        String publishedPast = seedEvent(
                organizerId, "Past published", "Grand Hall, London",
                Instant.now().minus(1, ChronoUnit.DAYS), 100, "10.00", EventStatus.PUBLISHED);
        mockMvc.perform(post("/api/events/{id}/complete", publishedPast))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.completedAt").isNotEmpty());

        // SOLD_OUT -> CANCELLED
        String soldOutToCancelled = seedEvent(
                organizerId, "Sold out to cancelled", "Grand Hall, London",
                Instant.now().plus(10, ChronoUnit.DAYS), 100, "10.00", EventStatus.SOLD_OUT);
        mockMvc.perform(post("/api/events/{id}/cancel", soldOutToCancelled)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cancelJson("Organizer withdrew")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledAt").isNotEmpty());

        // SOLD_OUT -> COMPLETED
        String soldOutPast = seedEvent(
                organizerId, "Sold out past", "Grand Hall, London",
                Instant.now().minus(1, ChronoUnit.DAYS), 100, "10.00", EventStatus.SOLD_OUT);
        mockMvc.perform(post("/api/events/{id}/complete", soldOutPast))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.completedAt").isNotEmpty());
    }

    @Test
    void publishedLifecycleFieldsAreReadableThroughGet() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = createEvent(organizerId, "Readable");

        mockMvc.perform(get("/api/events/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.publishedAt").value(nullValue()))
                .andExpect(jsonPath("$.soldOutAt").value(nullValue()))
                .andExpect(jsonPath("$.completedAt").value(nullValue()))
                .andExpect(jsonPath("$.cancelledAt").value(nullValue()))
                .andExpect(jsonPath("$.cancellationReason").value(nullValue()));

        publish(id);

        mockMvc.perform(get("/api/events/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.publishedAt").isNotEmpty());
    }

    @Test
    void terminalStatesRejectEveryFurtherTransition() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");

        String cancelled = seedEvent(
                organizerId, "Cancelled", "Grand Hall, London",
                Instant.now().plus(10, ChronoUnit.DAYS), 100, "10.00", EventStatus.CANCELLED);
        assertRejectedTransition(cancelled, "/publish", "Event status cannot change from CANCELLED to PUBLISHED");
        assertRejectedTransition(cancelled, "/sell-out", "Event status cannot change from CANCELLED to SOLD_OUT");
        assertRejectedTransition(cancelled, "/complete", "Event status cannot change from CANCELLED to COMPLETED");
        assertRejectedCancel(cancelled, "Event status cannot change from CANCELLED to CANCELLED");

        String completed = seedEvent(
                organizerId, "Completed", "Grand Hall, London",
                Instant.now().minus(1, ChronoUnit.DAYS), 100, "10.00", EventStatus.COMPLETED);
        assertRejectedTransition(completed, "/publish", "Event status cannot change from COMPLETED to PUBLISHED");
        assertRejectedTransition(completed, "/sell-out", "Event status cannot change from COMPLETED to SOLD_OUT");
        assertRejectedTransition(completed, "/complete", "Event status cannot change from COMPLETED to COMPLETED");
        assertRejectedCancel(completed, "Event status cannot change from COMPLETED to CANCELLED");
    }

    @Test
    void nonDraftPublishAndNonPublishedSellOutAreRejected() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");

        String published = createEvent(organizerId, "Already published");
        publish(published);
        assertRejectedTransition(
                published, "/publish", "Event status cannot change from PUBLISHED to PUBLISHED");

        String draft = createEvent(organizerId, "Still draft");
        assertRejectedTransition(
                draft, "/sell-out", "Event status cannot change from DRAFT to SOLD_OUT");
    }

    @Test
    void completeRejectsEventThatHasNotStartedYet() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = seedEvent(
                organizerId, "Future event", "Grand Hall, London",
                Instant.now().plus(10, ChronoUnit.DAYS), 100, "10.00", EventStatus.PUBLISHED);

        assertRejectedTransition(id, "/complete", "Event has not started yet");

        mockMvc.perform(get("/api/events/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.completedAt").value(nullValue()));
    }

    @Test
    void publishRequiresAtLeastTwentyFourHoursLeadTime() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");

        String tooSoon = createEvent(organizerId, "Too soon", Instant.now().plus(23, ChronoUnit.HOURS));
        assertRejectedTransition(
                tooSoon,
                "/publish",
                "Event must start at least 24 hours in the future to be published");

        mockMvc.perform(get("/api/events/{id}", tooSoon))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.publishedAt").value(nullValue()));

        String farEnough = createEvent(organizerId, "Far enough", Instant.now().plus(25, ChronoUnit.HOURS));
        mockMvc.perform(post("/api/events/{id}/publish", farEnough))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.publishedAt").isNotEmpty());
    }

    @Test
    void publishRejectsInvalidStoredFieldsWith400NamingEachField() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");

        assertPublishFieldError(organizerId, " ", "Grand Hall, London", 100, "10.00",
                "title", "title is required");
        assertPublishFieldError(organizerId, "Title", " ", 100, "10.00",
                "venue", "venue is required");
        assertPublishFieldError(organizerId, "Title", "Grand Hall, London", 0, "10.00",
                "capacity", "capacity must be at least 1");
        assertPublishFieldError(organizerId, "Title", "Grand Hall, London", 100, "-1.00",
                "ticketPrice", "ticketPrice must not be negative");
    }

    @Test
    void cancelValidatesReason() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = createEvent(organizerId, "Cancel validation");

        mockMvc.perform(post("/api/events/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.fieldErrors.reason").value("reason is required"));

        mockMvc.perform(post("/api/events/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cancelJson("   ")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.reason").value("reason is required"));

        String tooLong = "x".repeat(201);
        mockMvc.perform(post("/api/events/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cancelJson(tooLong)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.reason").exists());

        String exactLimit = "x".repeat(200);
        mockMvc.perform(post("/api/events/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cancelJson(exactLimit)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledAt").isNotEmpty())
                .andExpect(jsonPath("$.cancellationReason").value(exactLimit));
    }

    @Test
    void putNeverChangesStatus() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = createEvent(organizerId, "Put guard");

        mockMvc.perform(put("/api/events/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(organizerId, "Put guard", "ExCeL, London",
                                futureStartsAt(), 100, "10.00", "PUBLISHED")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message")
                        .value("Event status can only change through lifecycle endpoints"));

        mockMvc.perform(get("/api/events/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    void terminalEventsCannotBeEditedAtAll() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");

        String cancelled = createEvent(organizerId, "Cancelled edit");
        mockMvc.perform(post("/api/events/{id}/cancel", cancelled)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cancelJson("Venue unavailable")))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/events/{id}", cancelled)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(organizerId, "Cancelled edit", "ExCeL, London",
                                futureStartsAt(), 100, "10.00", "CANCELLED")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Event is immutable in status CANCELLED"));

        String completed = seedEvent(
                organizerId, "Completed edit", "Grand Hall, London",
                Instant.now().minus(1, ChronoUnit.DAYS), 100, "10.00", EventStatus.COMPLETED);

        mockMvc.perform(put("/api/events/{id}", completed)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(organizerId, "Completed edit", "ExCeL, London",
                                futureStartsAt(), 100, "10.00", "COMPLETED")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Event is immutable in status COMPLETED"));
    }

    @Test
    void deleteIsAllowedOnlyForDraftAndCancelled() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");

        String draft = createEvent(organizerId, "Deletable draft");
        mockMvc.perform(delete("/api/events/{id}", draft))
                .andExpect(status().isNoContent());

        String cancelled = createEvent(organizerId, "Deletable cancelled");
        mockMvc.perform(post("/api/events/{id}/cancel", cancelled)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cancelJson("Venue unavailable")))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/events/{id}", cancelled))
                .andExpect(status().isNoContent());

        String published = createEvent(organizerId, "Undeletable published");
        publish(published);
        assertRejectedDelete(published, "Event cannot be deleted in status PUBLISHED");

        String soldOut = seedEvent(
                organizerId, "Undeletable sold out", "Grand Hall, London",
                Instant.now().plus(10, ChronoUnit.DAYS), 100, "10.00", EventStatus.SOLD_OUT);
        assertRejectedDelete(soldOut, "Event cannot be deleted in status SOLD_OUT");

        String completed = seedEvent(
                organizerId, "Undeletable completed", "Grand Hall, London",
                Instant.now().minus(1, ChronoUnit.DAYS), 100, "10.00", EventStatus.COMPLETED);
        assertRejectedDelete(completed, "Event cannot be deleted in status COMPLETED");
    }

    @Test
    void lifecycleEndpointsReturn404ForUnknownId() throws Exception {
        String message = "Event not found: " + UNKNOWN_ID;

        mockMvc.perform(post("/api/events/{id}/publish", UNKNOWN_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value(message));

        mockMvc.perform(post("/api/events/{id}/sell-out", UNKNOWN_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(message));

        mockMvc.perform(post("/api/events/{id}/complete", UNKNOWN_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(message));

        mockMvc.perform(post("/api/events/{id}/cancel", UNKNOWN_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cancelJson("Venue unavailable")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(message));
    }

    private void publish(String id) throws Exception {
        mockMvc.perform(post("/api/events/{id}/publish", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));
    }

    private void assertRejectedTransition(String id, String path, String message) throws Exception {
        mockMvc.perform(post("/api/events/{id}" + path, id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value(message));
    }

    private void assertRejectedCancel(String id, String message) throws Exception {
        mockMvc.perform(post("/api/events/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cancelJson("Venue unavailable")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value(message));
    }

    private void assertRejectedDelete(String id, String message) throws Exception {
        mockMvc.perform(delete("/api/events/{id}", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(message));

        mockMvc.perform(get("/api/events/{id}", id))
                .andExpect(status().isOk());
    }

    private void assertPublishFieldError(
            UUID organizerId,
            String title,
            String venue,
            int capacity,
            String ticketPrice,
            String field,
            String message) throws Exception {
        String id = seedEvent(
                organizerId, title, venue, Instant.now().plus(30, ChronoUnit.DAYS),
                capacity, ticketPrice, EventStatus.DRAFT);

        mockMvc.perform(post("/api/events/{id}/publish", id))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.fieldErrors." + field).value(message));

        mockMvc.perform(get("/api/events/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"));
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

    private String createEvent(UUID organizerId, String title) throws Exception {
        return createEvent(organizerId, title, futureStartsAt());
    }

    private String createEvent(UUID organizerId, String title, Instant startsAt) throws Exception {
        return createEvent(organizerId, title, startsAt.toString());
    }

    private String createEvent(UUID organizerId, String title, String startsAt) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(
                                organizerId, title, "Grand Hall, London",
                                startsAt, 100, "10.00", "DRAFT")))
                .andExpect(status().isCreated())
                .andReturn();
        return readId(result);
    }

    private String seedEvent(
            UUID organizerId,
            String title,
            String venue,
            Instant startsAt,
            int capacity,
            String ticketPrice,
            EventStatus status) {
        Organizer organizer = organizerRepository.findById(organizerId).orElseThrow();
        Event event = new Event(
                organizer,
                title,
                venue,
                startsAt,
                capacity,
                new BigDecimal(ticketPrice),
                status);
        return eventRepository.save(event).getId().toString();
    }

    private String readId(MvcResult result) throws Exception {
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.get("id").asText();
    }

    private static String futureStartsAt() {
        return "2999-05-20T09:00:00Z";
    }

    private static String cancelJson(String reason) {
        return """
                {
                  "reason": "%s"
                }
                """.formatted(reason);
    }

    private static String eventJson(
            UUID organizerId,
            String title,
            String venue,
            String startsAt,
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
