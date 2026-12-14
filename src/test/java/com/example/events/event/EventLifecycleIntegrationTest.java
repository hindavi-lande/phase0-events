package com.example.events.event;

import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.events.organizer.Organizer;
import com.example.events.organizer.OrganizerRepository;
import com.example.events.organizer.OrganizerStatus;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EventLifecycleIntegrationTest {

    private static final String CANCEL_BODY = "{\"reason\":\"Venue unavailable\"}";

    @Autowired
    private MockMvc mockMvc;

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
    void publishMovesDraftToPublishedAndRecordsTimestamp() throws Exception {
        Event event = seedEvent(in24Hours(), EventStatus.DRAFT);

        mockMvc.perform(post("/api/events/{id}/publish", event.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(event.getId().toString()))
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.publishedAt").value(notNullValue()))
                .andExpect(jsonPath("$.soldOutAt").value(nullValue()))
                .andExpect(jsonPath("$.completedAt").value(nullValue()))
                .andExpect(jsonPath("$.cancelledAt").value(nullValue()))
                .andExpect(jsonPath("$.cancellationReason").value(nullValue()));
    }

    @Test
    void publishRejectsEventStartingWithin24Hours() throws Exception {
        Event event = seedEvent(Instant.now().plus(Duration.ofHours(23)), EventStatus.DRAFT);

        mockMvc.perform(post("/api/events/{id}/publish", event.getId()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message")
                        .value("Event must start at least 24 hours in the future to be published"));

        mockMvc.perform(get("/api/events/{id}", event.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.publishedAt").value(nullValue()));
    }

    @Test
    void publishAcceptsEventStartingBeyond24Hours() throws Exception {
        Event event = seedEvent(Instant.now().plus(Duration.ofHours(25)), EventStatus.DRAFT);

        mockMvc.perform(post("/api/events/{id}/publish", event.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));
    }

    @Test
    void publishRejectsBlankTitleAndVenue() throws Exception {
        Event event = seedEvent(
                persistOrganizer("ada@example.com"),
                " ",
                " ",
                in24Hours(),
                500,
                new BigDecimal("99.00"),
                EventStatus.DRAFT);

        mockMvc.perform(post("/api/events/{id}/publish", event.getId()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.title").value("title is required"))
                .andExpect(jsonPath("$.fieldErrors.venue").value("venue is required"));
    }

    @Test
    void publishRejectsNonPositiveCapacityAndNegativeTicketPrice() throws Exception {
        Event event = seedEvent(
                persistOrganizer("ada@example.com"),
                "Spring Tech Conference",
                "Grand Hall, London",
                in24Hours(),
                0,
                new BigDecimal("-1.00"),
                EventStatus.DRAFT);

        mockMvc.perform(post("/api/events/{id}/publish", event.getId()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.capacity").value("capacity must be at least 1"))
                .andExpect(jsonPath("$.fieldErrors.ticketPrice").value("ticketPrice must not be negative"));
    }

    @Test
    void cancelMovesDraftPublishedAndSoldOutToCancelled() throws Exception {
        for (EventStatus from : List.of(EventStatus.DRAFT, EventStatus.PUBLISHED, EventStatus.SOLD_OUT)) {
            Event event = seedEvent(in24Hours(), from);

            mockMvc.perform(post("/api/events/{id}/cancel", event.getId())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(CANCEL_BODY))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CANCELLED"))
                    .andExpect(jsonPath("$.cancelledAt").value(notNullValue()))
                    .andExpect(jsonPath("$.cancellationReason").value("Venue unavailable"));
        }
    }

    @Test
    void cancelRejectsMissingBlankAndOverlongReason() throws Exception {
        Event event = seedEvent(in24Hours(), EventStatus.DRAFT);

        mockMvc.perform(post("/api/events/{id}/cancel", event.getId())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.reason").value("reason is required"));

        mockMvc.perform(post("/api/events/{id}/cancel", event.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.reason").value("reason is required"));

        mockMvc.perform(post("/api/events/{id}/cancel", event.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"" + "a".repeat(201) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.reason").isNotEmpty());

        mockMvc.perform(get("/api/events/{id}", event.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.cancelledAt").value(nullValue()))
                .andExpect(jsonPath("$.cancellationReason").value(nullValue()));
    }

    @Test
    void sellOutMovesPublishedToSoldOut() throws Exception {
        Event event = seedEvent(in24Hours(), EventStatus.PUBLISHED);

        mockMvc.perform(post("/api/events/{id}/sell-out", event.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SOLD_OUT"))
                .andExpect(jsonPath("$.soldOutAt").value(notNullValue()));
    }

    @Test
    void completeMovesPublishedAndSoldOutToCompleted() throws Exception {
        for (EventStatus from : List.of(EventStatus.PUBLISHED, EventStatus.SOLD_OUT)) {
            Event event = seedEvent(Instant.now().minus(Duration.ofHours(1)), from);

            mockMvc.perform(post("/api/events/{id}/complete", event.getId()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("COMPLETED"))
                    .andExpect(jsonPath("$.completedAt").value(notNullValue()));
        }
    }

    @Test
    void completeRejectsEventThatHasNotStarted() throws Exception {
        Event event = seedEvent(in24Hours(), EventStatus.PUBLISHED);

        mockMvc.perform(post("/api/events/{id}/complete", event.getId()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Event has not started yet"));
    }

    @Test
    void terminalStatesRejectEveryLifecycleAction() throws Exception {
        Map<String, String> targets = Map.of(
                "publish", "PUBLISHED",
                "cancel", "CANCELLED",
                "sell-out", "SOLD_OUT",
                "complete", "COMPLETED");

        for (EventStatus terminal : List.of(EventStatus.CANCELLED, EventStatus.COMPLETED)) {
            Event event = seedEvent(in24Hours(), terminal);

            for (Map.Entry<String, String> action : targets.entrySet()) {
                performAction(event.getId(), action.getKey())
                        .andExpect(status().isConflict())
                        .andExpect(jsonPath("$.status").value(409))
                        .andExpect(jsonPath("$.error").value("Conflict"))
                        .andExpect(jsonPath("$.message").value(
                                "Event status cannot change from " + terminal + " to " + action.getValue()));
            }
        }
    }

    @Test
    void illegalNonTerminalTransitionsAreRejected() throws Exception {
        assertTransitionRejected(EventStatus.DRAFT, "sell-out", "SOLD_OUT");
        assertTransitionRejected(EventStatus.DRAFT, "complete", "COMPLETED");
        assertTransitionRejected(EventStatus.SOLD_OUT, "publish", "PUBLISHED");
        assertTransitionRejected(EventStatus.PUBLISHED, "publish", "PUBLISHED");
    }

    @Test
    void putRejectsStatusChangeAndLeavesEventUnchanged() throws Exception {
        Event event = seedEvent(in24Hours(), EventStatus.DRAFT);
        UUID organizerId = event.getOrganizer().getId();

        mockMvc.perform(put("/api/events/{id}", event.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(
                                organizerId, "Spring Tech Conference 2027", "ExCeL, London",
                                "2999-06-10T09:00:00Z", 800, "129.50", "PUBLISHED")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Event status can only change through lifecycle endpoints"));

        mockMvc.perform(get("/api/events/{id}", event.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.title").value("Spring Tech Conference"))
                .andExpect(jsonPath("$.capacity").value(500));
    }

    @Test
    void putUpdatesFieldsWhenStatusMatches() throws Exception {
        Event event = seedEvent(in24Hours(), EventStatus.PUBLISHED);
        UUID organizerId = event.getOrganizer().getId();

        mockMvc.perform(put("/api/events/{id}", event.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(
                                organizerId, "Spring Tech Conference 2027", "ExCeL, London",
                                "2999-06-10T09:00:00Z", 800, "129.50", "PUBLISHED")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Spring Tech Conference 2027"))
                .andExpect(jsonPath("$.capacity").value(800))
                .andExpect(jsonPath("$.status").value("PUBLISHED"));
    }

    @Test
    void putRejectsTerminalStates() throws Exception {
        for (EventStatus terminal : List.of(EventStatus.CANCELLED, EventStatus.COMPLETED)) {
            Event event = seedEvent(in24Hours(), terminal);

            mockMvc.perform(put("/api/events/{id}", event.getId())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(eventJson(
                                    event.getOrganizer().getId(), "Spring Tech Conference 2027",
                                    "ExCeL, London", "2999-06-10T09:00:00Z", 800, "129.50",
                                    terminal.name())))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value("Event is immutable in status " + terminal));
        }
    }

    @Test
    void deleteIsRestrictedByStatus() throws Exception {
        for (EventStatus status : List.of(EventStatus.PUBLISHED, EventStatus.SOLD_OUT, EventStatus.COMPLETED)) {
            Event event = seedEvent(in24Hours(), status);

            mockMvc.perform(delete("/api/events/{id}", event.getId()))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value("Event cannot be deleted in status " + status));
        }

        for (EventStatus status : List.of(EventStatus.DRAFT, EventStatus.CANCELLED)) {
            Event event = seedEvent(in24Hours(), status);

            mockMvc.perform(delete("/api/events/{id}", event.getId()))
                    .andExpect(status().isNoContent());
        }
    }

    @Test
    void unknownIdReturns404FromEveryLifecycleEndpoint() throws Exception {
        UUID id = UUID.randomUUID();

        for (String action : List.of("publish", "cancel", "sell-out", "complete")) {
            performAction(id, action)
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404))
                    .andExpect(jsonPath("$.error").value("Not Found"))
                    .andExpect(jsonPath("$.message").value("Event not found: " + id));
        }
    }

    @Test
    void newEventsExposeNullAuditFields() throws Exception {
        Event event = seedEvent(in24Hours(), EventStatus.DRAFT);

        mockMvc.perform(get("/api/events/{id}", event.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publishedAt").value(nullValue()))
                .andExpect(jsonPath("$.soldOutAt").value(nullValue()))
                .andExpect(jsonPath("$.completedAt").value(nullValue()))
                .andExpect(jsonPath("$.cancelledAt").value(nullValue()))
                .andExpect(jsonPath("$.cancellationReason").value(nullValue()));
    }

    private void assertTransitionRejected(EventStatus from, String action, String target) throws Exception {
        Event event = seedEvent(in24Hours(), from);

        performAction(event.getId(), action)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Event status cannot change from " + from + " to " + target));
    }

    private ResultActions performAction(UUID id, String action) throws Exception {
        MockHttpServletRequestBuilder builder = post("/api/events/{id}/" + action, id);

        if ("cancel".equals(action)) {
            builder.contentType(MediaType.APPLICATION_JSON).content(CANCEL_BODY);
        }

        return mockMvc.perform(builder);
    }

    private Organizer persistOrganizer(String email) {
        Organizer organizer = new Organizer(
                "Ada",
                "Lovelace",
                email,
                "+44 20 7946 0958",
                "Analytical Engines Ltd",
                OrganizerStatus.ACTIVE);
        return organizerRepository.save(organizer);
    }

    private Event seedEvent(Instant startsAt, EventStatus status) {
        return seedEvent(
                persistOrganizer(UUID.randomUUID() + "@example.com"),
                "Spring Tech Conference",
                "Grand Hall, London",
                startsAt,
                500,
                new BigDecimal("99.00"),
                status);
    }

    private Event seedEvent(
            Organizer organizer,
            String title,
            String venue,
            Instant startsAt,
            int capacity,
            BigDecimal ticketPrice,
            EventStatus status) {
        Event event = new Event(organizer, title, venue, startsAt, capacity, ticketPrice, status);
        return eventRepository.save(event);
    }

    private static Instant in24Hours() {
        return Instant.now().plus(Duration.ofHours(25));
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
