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
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EventLifecycleIntegrationTest {

    private static final UUID UNKNOWN_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OrganizerRepository organizerRepository;

    @Autowired
    private EventRepository eventRepository;

    private Organizer organizer;

    @BeforeEach
    void clean() {
        eventRepository.deleteAll();
        organizerRepository.deleteAll();
        organizer = organizerRepository.save(new Organizer(
                "Ada",
                "Lovelace",
                "ada@example.com",
                "+44 20 7946 0958",
                "Analytical Engines Ltd",
                OrganizerStatus.ACTIVE));
    }

    @Test
    void publishMovesDraftToPublished() throws Exception {
        Event event = persistEvent(EventStatus.DRAFT, Instant.now().plus(48, ChronoUnit.HOURS));

        mockMvc.perform(post("/api/events/{id}/publish", event.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(event.getId().toString()))
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.publishedAt").exists())
                .andExpect(jsonPath("$.soldOutAt").value(nullValue()))
                .andExpect(jsonPath("$.completedAt").value(nullValue()))
                .andExpect(jsonPath("$.cancelledAt").value(nullValue()))
                .andExpect(jsonPath("$.cancellationReason").value(nullValue()));
    }

    @Test
    void cancelMovesDraftToCancelled() throws Exception {
        Event event = persistEvent(EventStatus.DRAFT, Instant.now().plus(48, ChronoUnit.HOURS));

        mockMvc.perform(post("/api/events/{id}/cancel", event.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"  Venue unavailable  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledAt").exists())
                .andExpect(jsonPath("$.cancellationReason").value("Venue unavailable"));
    }

    @Test
    void sellOutMovesPublishedToSoldOut() throws Exception {
        Event event = persistEvent(EventStatus.PUBLISHED, Instant.now().plus(48, ChronoUnit.HOURS));

        mockMvc.perform(post("/api/events/{id}/sell-out", event.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SOLD_OUT"))
                .andExpect(jsonPath("$.soldOutAt").exists());
    }

    @Test
    void cancelMovesPublishedToCancelled() throws Exception {
        Event event = persistEvent(EventStatus.PUBLISHED, Instant.now().plus(48, ChronoUnit.HOURS));

        mockMvc.perform(post("/api/events/{id}/cancel", event.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Lineup changed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledAt").exists())
                .andExpect(jsonPath("$.cancellationReason").value("Lineup changed"));
    }

    @Test
    void completeMovesPublishedToCompleted() throws Exception {
        Event event = persistEvent(EventStatus.PUBLISHED, Instant.now().minus(2, ChronoUnit.HOURS));

        mockMvc.perform(post("/api/events/{id}/complete", event.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.completedAt").exists());
    }

    @Test
    void cancelMovesSoldOutToCancelled() throws Exception {
        Event event = persistEvent(EventStatus.SOLD_OUT, Instant.now().plus(48, ChronoUnit.HOURS));

        mockMvc.perform(post("/api/events/{id}/cancel", event.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Venue unavailable\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledAt").exists())
                .andExpect(jsonPath("$.cancellationReason").value("Venue unavailable"));
    }

    @Test
    void completeMovesSoldOutToCompleted() throws Exception {
        Event event = persistEvent(EventStatus.SOLD_OUT, Instant.now().minus(2, ChronoUnit.HOURS));

        mockMvc.perform(post("/api/events/{id}/complete", event.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.completedAt").exists());
    }

    @Test
    void publishRejectedFromCancelled() throws Exception {
        Event event = persistEvent(EventStatus.CANCELLED, Instant.now().plus(48, ChronoUnit.HOURS));

        expectConflict(
                post("/api/events/{id}/publish", event.getId()),
                "Event status cannot change from CANCELLED to PUBLISHED");
    }

    @Test
    void sellOutRejectedFromCompleted() throws Exception {
        Event event = persistEvent(EventStatus.COMPLETED, Instant.now().minus(2, ChronoUnit.HOURS));

        expectConflict(
                post("/api/events/{id}/sell-out", event.getId()),
                "Event status cannot change from COMPLETED to SOLD_OUT");
    }

    @Test
    void cancelRejectedFromCompleted() throws Exception {
        Event event = persistEvent(EventStatus.COMPLETED, Instant.now().minus(2, ChronoUnit.HOURS));

        mockMvc.perform(post("/api/events/{id}/cancel", event.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Too late\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Event status cannot change from COMPLETED to CANCELLED"));
    }

    @Test
    void cancelRejectedFromCancelled() throws Exception {
        Event event = persistEvent(EventStatus.CANCELLED, Instant.now().plus(48, ChronoUnit.HOURS));

        mockMvc.perform(post("/api/events/{id}/cancel", event.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Again\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Event status cannot change from CANCELLED to CANCELLED"));
    }

    @Test
    void completeRejectedFromCompleted() throws Exception {
        Event event = persistEvent(EventStatus.COMPLETED, Instant.now().minus(2, ChronoUnit.HOURS));

        expectConflict(
                post("/api/events/{id}/complete", event.getId()),
                "Event status cannot change from COMPLETED to COMPLETED");
    }

    @Test
    void sellOutRejectedFromDraft() throws Exception {
        Event event = persistEvent(EventStatus.DRAFT, Instant.now().plus(48, ChronoUnit.HOURS));

        expectConflict(
                post("/api/events/{id}/sell-out", event.getId()),
                "Event status cannot change from DRAFT to SOLD_OUT");
    }

    @Test
    void completeRejectedFromDraft() throws Exception {
        Event event = persistEvent(EventStatus.DRAFT, Instant.now().minus(2, ChronoUnit.HOURS));

        expectConflict(
                post("/api/events/{id}/complete", event.getId()),
                "Event status cannot change from DRAFT to COMPLETED");
    }

    @Test
    void publishRequiresAtLeast24HoursNotice() throws Exception {
        Event event = persistEvent(EventStatus.DRAFT, Instant.now().plus(23, ChronoUnit.HOURS));

        expectConflict(
                post("/api/events/{id}/publish", event.getId()),
                "Event must start at least 24 hours in the future to be published");
    }

    @Test
    void completeRejectedWhenEventHasNotStarted() throws Exception {
        Event event = persistEvent(EventStatus.PUBLISHED, Instant.now().plus(48, ChronoUnit.HOURS));

        expectConflict(
                post("/api/events/{id}/complete", event.getId()),
                "Event has not started yet");
    }

    @Test
    void publishRejectsIncompleteEventWithFieldErrors() throws Exception {
        Event event = eventRepository.save(new Event(
                organizer,
                " ",
                "",
                Instant.now().plus(48, ChronoUnit.HOURS),
                0,
                new BigDecimal("-1.00"),
                EventStatus.DRAFT));

        mockMvc.perform(post("/api/events/{id}/publish", event.getId()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.title").value("title is required"))
                .andExpect(jsonPath("$.fieldErrors.venue").value("venue is required"))
                .andExpect(jsonPath("$.fieldErrors.capacity").value("capacity must be positive"))
                .andExpect(jsonPath("$.fieldErrors.ticketPrice")
                        .value("ticketPrice must not be negative"));
    }

    @Test
    void cancelRejectsMissingReason() throws Exception {
        Event event = persistEvent(EventStatus.DRAFT, Instant.now().plus(48, ChronoUnit.HOURS));

        mockMvc.perform(post("/api/events/{id}/cancel", event.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.reason").value("reason is required"));
    }

    @Test
    void cancelRejectsBlankReason() throws Exception {
        Event event = persistEvent(EventStatus.DRAFT, Instant.now().plus(48, ChronoUnit.HOURS));

        mockMvc.perform(post("/api/events/{id}/cancel", event.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.reason").value("reason is required"));
    }

    @Test
    void cancelRejectsOverlongReason() throws Exception {
        Event event = persistEvent(EventStatus.DRAFT, Instant.now().plus(48, ChronoUnit.HOURS));

        mockMvc.perform(post("/api/events/{id}/cancel", event.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"" + "a".repeat(201) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.reason").exists());
    }

    @Test
    void updateRejectsStatusChange() throws Exception {
        Event event = persistEvent(EventStatus.DRAFT, Instant.now().plus(48, ChronoUnit.HOURS));

        expectConflict(
                put("/api/events/{id}", event.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(Instant.now().plus(48, ChronoUnit.HOURS), EventStatus.PUBLISHED)),
                "Event status can only change through lifecycle endpoints");
    }

    @Test
    void updateAcceptsMatchingStatus() throws Exception {
        Event event = persistEvent(EventStatus.DRAFT, Instant.now().plus(48, ChronoUnit.HOURS));

        mockMvc.perform(put("/api/events/{id}", event.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(Instant.now().plus(48, ChronoUnit.HOURS), EventStatus.DRAFT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    void updateAcceptsOmittedStatus() throws Exception {
        Event event = persistEvent(EventStatus.DRAFT, Instant.now().plus(48, ChronoUnit.HOURS));

        mockMvc.perform(put("/api/events/{id}", event.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJsonWithoutStatus(Instant.now().plus(48, ChronoUnit.HOURS))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    void updateRejectsCancelledEvent() throws Exception {
        Event event = persistEvent(EventStatus.CANCELLED, Instant.now().plus(48, ChronoUnit.HOURS));

        expectConflict(
                put("/api/events/{id}", event.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(Instant.now().plus(48, ChronoUnit.HOURS), EventStatus.CANCELLED)),
                "Event is immutable in status CANCELLED");
    }

    @Test
    void updateRejectsCompletedEvent() throws Exception {
        Event event = persistEvent(EventStatus.COMPLETED, Instant.now().minus(2, ChronoUnit.HOURS));

        expectConflict(
                put("/api/events/{id}", event.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJsonWithoutStatus(Instant.now().plus(48, ChronoUnit.HOURS))),
                "Event is immutable in status COMPLETED");
    }

    @Test
    void deleteRejectsLiveAndTerminalCompletedStatuses() throws Exception {
        for (EventStatus status : List.of(
                EventStatus.PUBLISHED, EventStatus.SOLD_OUT, EventStatus.COMPLETED)) {
            Event event = persistEvent(status, Instant.now().minus(2, ChronoUnit.HOURS));

            expectConflict(
                    delete("/api/events/{id}", event.getId()),
                    "Event cannot be deleted in status " + status);
        }
    }

    @Test
    void deleteAllowsDraftAndCancelled() throws Exception {
        for (EventStatus status : List.of(EventStatus.DRAFT, EventStatus.CANCELLED)) {
            Event event = persistEvent(status, Instant.now().plus(48, ChronoUnit.HOURS));

            mockMvc.perform(delete("/api/events/{id}", event.getId()))
                    .andExpect(status().isNoContent());
        }
    }

    @Test
    void errorEnvelopeShapeIsPreserved() throws Exception {
        Event event = persistEvent(EventStatus.PUBLISHED, Instant.now().plus(48, ChronoUnit.HOURS));

        mockMvc.perform(delete("/api/events/{id}", event.getId()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value("Event cannot be deleted in status PUBLISHED"))
                .andExpect(jsonPath("$.fieldErrors").isMap());
    }

    @Test
    void createRejectsMissingStatus() throws Exception {
        mockMvc.perform(post("/api/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJsonWithoutStatus(Instant.now().plus(48, ChronoUnit.HOURS))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.status").value("status is required"));
    }

    @Test
    void unknownIdsReturn404OnLifecycleEndpoints() throws Exception {
        for (String action : List.of("publish", "sell-out", "complete")) {
            mockMvc.perform(post("/api/events/{id}/" + action, UNKNOWN_ID))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404))
                    .andExpect(jsonPath("$.message").value("Event not found: " + UNKNOWN_ID));
        }

        mockMvc.perform(post("/api/events/{id}/cancel", UNKNOWN_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Venue unavailable\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Event not found: " + UNKNOWN_ID));
    }

    @Test
    void unknownIdsReturn404OnUpdateAndDelete() throws Exception {
        mockMvc.perform(put("/api/events/{id}", UNKNOWN_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(Instant.now().plus(48, ChronoUnit.HOURS), EventStatus.DRAFT)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Event not found: " + UNKNOWN_ID));

        mockMvc.perform(delete("/api/events/{id}", UNKNOWN_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Event not found: " + UNKNOWN_ID));
    }

    private Event persistEvent(EventStatus status, Instant startsAt) {
        return eventRepository.save(new Event(
                organizer,
                "Spring Tech Conference",
                "Grand Hall, London",
                startsAt,
                500,
                new BigDecimal("99.00"),
                status));
    }

    private String eventJson(Instant startsAt, EventStatus status) {
        return """
                {
                  "organizerId": "%s",
                  "title": "Spring Tech Conference",
                  "venue": "Grand Hall, London",
                  "startsAt": "%s",
                  "capacity": 500,
                  "ticketPrice": 99.00,
                  "status": "%s"
                }
                """.formatted(organizer.getId(), startsAt, status);
    }

    private String eventJsonWithoutStatus(Instant startsAt) {
        return """
                {
                  "organizerId": "%s",
                  "title": "Spring Tech Conference",
                  "venue": "Grand Hall, London",
                  "startsAt": "%s",
                  "capacity": 500,
                  "ticketPrice": 99.00
                }
                """.formatted(organizer.getId(), startsAt);
    }

    private void expectConflict(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
            String message) throws Exception {
        mockMvc.perform(request)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value(message));
    }
}
