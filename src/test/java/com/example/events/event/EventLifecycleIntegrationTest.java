package com.example.events.event;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.events.organizer.Organizer;
import com.example.events.organizer.OrganizerRepository;
import com.example.events.organizer.OrganizerStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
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

    private static final UUID UNKNOWN_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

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

    // ---------- legal transition matrix ----------

    @Test
    void draftToPublishedRecordsPublishedAt() throws Exception {
        UUID id = seedEvent(EventStatus.DRAFT, future());

        mockMvc.perform(post("/api/events/{id}/publish", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.publishedAt").exists())
                .andExpect(jsonPath("$.soldOutAt").doesNotExist())
                .andExpect(jsonPath("$.completedAt").doesNotExist())
                .andExpect(jsonPath("$.cancelledAt").doesNotExist())
                .andExpect(jsonPath("$.cancellationReason").doesNotExist());
    }

    @Test
    void draftToCancelledRecordsCancelledAtAndReason() throws Exception {
        UUID id = seedEvent(EventStatus.DRAFT, future());

        mockMvc.perform(post("/api/events/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cancelBody("Venue unavailable")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledAt").exists())
                .andExpect(jsonPath("$.cancellationReason").value("Venue unavailable"))
                .andExpect(jsonPath("$.publishedAt").doesNotExist())
                .andExpect(jsonPath("$.soldOutAt").doesNotExist())
                .andExpect(jsonPath("$.completedAt").doesNotExist());

        mockMvc.perform(get("/api/events/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancellationReason").value("Venue unavailable"));
    }

    @Test
    void publishedToSoldOutRecordsSoldOutAt() throws Exception {
        UUID id = seedEvent(EventStatus.PUBLISHED, future());

        mockMvc.perform(post("/api/events/{id}/sell-out", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SOLD_OUT"))
                .andExpect(jsonPath("$.soldOutAt").exists())
                .andExpect(jsonPath("$.publishedAt").doesNotExist())
                .andExpect(jsonPath("$.completedAt").doesNotExist());
    }

    @Test
    void publishedToCancelledRecordsCancelledAtAndReason() throws Exception {
        UUID id = seedEvent(EventStatus.PUBLISHED, future());

        mockMvc.perform(post("/api/events/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cancelBody("Low attendance")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledAt").exists())
                .andExpect(jsonPath("$.cancellationReason").value("Low attendance"));
    }

    @Test
    void publishedToCompletedRecordsCompletedAt() throws Exception {
        UUID id = seedEvent(EventStatus.PUBLISHED, past());

        mockMvc.perform(post("/api/events/{id}/complete", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.completedAt").exists());
    }

    @Test
    void soldOutToCancelledRecordsCancelledAtAndReason() throws Exception {
        UUID id = seedEvent(EventStatus.SOLD_OUT, future());

        mockMvc.perform(post("/api/events/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cancelBody("Venue unavailable")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledAt").exists())
                .andExpect(jsonPath("$.cancellationReason").value("Venue unavailable"));
    }

    @Test
    void soldOutToCompletedRecordsCompletedAt() throws Exception {
        UUID id = seedEvent(EventStatus.SOLD_OUT, past());

        mockMvc.perform(post("/api/events/{id}/complete", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.completedAt").exists());
    }

    // ---------- illegal transitions ----------

    @ParameterizedTest
    @MethodSource("illegalTransitions")
    void illegalTransitionsReturn409WithExactMessage(
            EventStatus from, String action, EventStatus target, String body) throws Exception {
        UUID id = seedEvent(from, past());

        MockHttpServletRequestBuilder request = post("/api/events/{id}/{action}", id, action);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }

        ResultActions result = mockMvc.perform(request)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value(
                        "Event status cannot change from " + from + " to " + target))
                .andExpect(jsonPath("$.fieldErrors").isEmpty());

        result.andExpect(jsonPath("$.message").exists());
    }

    private static Stream<Arguments> illegalTransitions() {
        String reason = cancelBodyStatic("Venue unavailable");
        return Stream.of(
                Arguments.of(EventStatus.DRAFT, "sell-out", EventStatus.SOLD_OUT, null),
                Arguments.of(EventStatus.DRAFT, "complete", EventStatus.COMPLETED, null),
                Arguments.of(EventStatus.PUBLISHED, "publish", EventStatus.PUBLISHED, null),
                Arguments.of(EventStatus.SOLD_OUT, "publish", EventStatus.PUBLISHED, null),
                Arguments.of(EventStatus.SOLD_OUT, "sell-out", EventStatus.SOLD_OUT, null),
                Arguments.of(EventStatus.CANCELLED, "publish", EventStatus.PUBLISHED, null),
                Arguments.of(EventStatus.CANCELLED, "cancel", EventStatus.CANCELLED, reason),
                Arguments.of(EventStatus.CANCELLED, "sell-out", EventStatus.SOLD_OUT, null),
                Arguments.of(EventStatus.CANCELLED, "complete", EventStatus.COMPLETED, null),
                Arguments.of(EventStatus.COMPLETED, "publish", EventStatus.PUBLISHED, null),
                Arguments.of(EventStatus.COMPLETED, "cancel", EventStatus.CANCELLED, reason),
                Arguments.of(EventStatus.COMPLETED, "sell-out", EventStatus.SOLD_OUT, null),
                Arguments.of(EventStatus.COMPLETED, "complete", EventStatus.COMPLETED, null));
    }

    // ---------- publish guards ----------

    @Test
    void publishRejectsStartsAtUnder24Hours() throws Exception {
        UUID id = seedEvent(EventStatus.DRAFT, Instant.now().plus(Duration.ofHours(23)));

        mockMvc.perform(post("/api/events/{id}/publish", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value(
                        "Event must start at least 24 hours in the future to be published"))
                .andExpect(jsonPath("$.fieldErrors").isEmpty());
    }

    @Test
    void publishAcceptsStartsAtAtLeast24HoursAhead() throws Exception {
        UUID id = seedEvent(EventStatus.DRAFT, Instant.now().plus(Duration.ofHours(25)));

        mockMvc.perform(post("/api/events/{id}/publish", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.publishedAt").exists());
    }

    @Test
    void publishRejectsInvalidFieldsWith400FieldErrors() throws Exception {
        Organizer organizer = persistOrganizer();
        Event event = new Event(
                organizer,
                " ",
                " ",
                future(),
                0,
                new BigDecimal("-1.00"),
                EventStatus.DRAFT);
        UUID id = eventRepository.save(event).getId();

        mockMvc.perform(post("/api/events/{id}/publish", id))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.title").value("title is required"))
                .andExpect(jsonPath("$.fieldErrors.venue").value("venue is required"))
                .andExpect(jsonPath("$.fieldErrors.capacity").value("capacity must be at least 1"))
                .andExpect(jsonPath("$.fieldErrors.ticketPrice")
                        .value("ticketPrice must not be negative"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    // ---------- cancel reason validation ----------

    @Test
    void cancelWithMissingReasonReturns400WithFieldError() throws Exception {
        UUID id = seedEvent(EventStatus.DRAFT, future());

        mockMvc.perform(post("/api/events/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.reason").value("reason is required"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void cancelWithBlankReasonReturns400WithFieldError() throws Exception {
        UUID id = seedEvent(EventStatus.DRAFT, future());

        mockMvc.perform(post("/api/events/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cancelBody("   ")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.reason").value("reason is required"));
    }

    @Test
    void cancelAccepts200CharacterReason() throws Exception {
        UUID id = seedEvent(EventStatus.DRAFT, future());
        String reason = "a".repeat(200);

        mockMvc.perform(post("/api/events/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cancelBody(reason)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancellationReason").value(reason))
                .andExpect(jsonPath("$.cancelledAt").exists());
    }

    @Test
    void cancelRejects201CharacterReasonWithFieldError() throws Exception {
        UUID id = seedEvent(EventStatus.DRAFT, future());

        mockMvc.perform(post("/api/events/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cancelBody("a".repeat(201))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.reason")
                        .value("reason must be at most 200 characters"));
    }

    // ---------- complete guards ----------

    @Test
    void completePublishedEventNotStartedYetReturns409() throws Exception {
        UUID id = seedEvent(EventStatus.PUBLISHED, future());

        mockMvc.perform(post("/api/events/{id}/complete", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Event has not started yet"));
    }

    @Test
    void completeSoldOutEventNotStartedYetReturns409() throws Exception {
        UUID id = seedEvent(EventStatus.SOLD_OUT, future());

        mockMvc.perform(post("/api/events/{id}/complete", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Event has not started yet"));
    }

    // ---------- update guards ----------

    @Test
    void updateRejectsStatusChangeWith409() throws Exception {
        UUID organizerId = persistOrganizer().getId();
        UUID id = seedEvent(EventStatus.DRAFT, future());

        mockMvc.perform(put("/api/events/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(
                                organizerId, "Spring Tech Conference", "Grand Hall, London",
                                "2999-05-20T09:00:00Z", 500, "99.00", "PUBLISHED")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message")
                        .value("Event status can only change through lifecycle endpoints"))
                .andExpect(jsonPath("$.fieldErrors").isEmpty())
                .andExpect(jsonPath("$.timestamp").exists());

        mockMvc.perform(get("/api/events/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    void updateWithMatchingStatusChangesFieldsOnly() throws Exception {
        UUID organizerId = persistOrganizer().getId();
        UUID id = seedEvent(EventStatus.DRAFT, future());

        mockMvc.perform(put("/api/events/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(
                                organizerId, "Spring Tech Conference 2027", "ExCeL, London",
                                "2999-06-10T09:00:00Z", 800, "129.50", "DRAFT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Spring Tech Conference 2027"))
                .andExpect(jsonPath("$.venue").value("ExCeL, London"))
                .andExpect(jsonPath("$.capacity").value(800))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.publishedAt").doesNotExist());
    }

    @ParameterizedTest
    @MethodSource("terminalStatuses")
    void updateRejectsTerminalEventsWith409(EventStatus status) throws Exception {
        UUID organizerId = persistOrganizer().getId();
        UUID id = seedEvent(status, future());

        mockMvc.perform(put("/api/events/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(
                                organizerId, "Spring Tech Conference", "Grand Hall, London",
                                "2999-05-20T09:00:00Z", 500, "99.00", status.name())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value("Event is immutable in status " + status))
                .andExpect(jsonPath("$.fieldErrors").isEmpty());
    }

    private static Stream<EventStatus> terminalStatuses() {
        return Stream.of(EventStatus.CANCELLED, EventStatus.COMPLETED);
    }

    // ---------- delete guards ----------

    @ParameterizedTest
    @MethodSource("deletableStatuses")
    void deleteAllowedForDraftAndCancelled(EventStatus status) throws Exception {
        UUID id = seedEvent(status, future());

        mockMvc.perform(delete("/api/events/{id}", id))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/events/{id}", id))
                .andExpect(status().isNotFound());
    }

    private static Stream<EventStatus> deletableStatuses() {
        return Stream.of(EventStatus.DRAFT, EventStatus.CANCELLED);
    }

    @ParameterizedTest
    @MethodSource("nonDeletableStatuses")
    void deleteRejectedForPublishedSoldOutAndCompleted(EventStatus status) throws Exception {
        UUID id = seedEvent(status, future());

        mockMvc.perform(delete("/api/events/{id}", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value("Event cannot be deleted in status " + status))
                .andExpect(jsonPath("$.fieldErrors").isEmpty())
                .andExpect(jsonPath("$.timestamp").exists());
    }

    private static Stream<EventStatus> nonDeletableStatuses() {
        return Stream.of(EventStatus.PUBLISHED, EventStatus.SOLD_OUT, EventStatus.COMPLETED);
    }

    // ---------- unknown ids ----------

    @Test
    void lifecycleEndpointsReturn404ForUnknownId() throws Exception {
        assertNotFound(mockMvc.perform(post("/api/events/{id}/publish", UNKNOWN_ID)));
        assertNotFound(mockMvc.perform(post("/api/events/{id}/cancel", UNKNOWN_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cancelBody("Venue unavailable"))));
        assertNotFound(mockMvc.perform(post("/api/events/{id}/sell-out", UNKNOWN_ID)));
        assertNotFound(mockMvc.perform(post("/api/events/{id}/complete", UNKNOWN_ID)));
    }

    private void assertNotFound(ResultActions actions) throws Exception {
        actions.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Event not found: " + UNKNOWN_ID))
                .andExpect(jsonPath("$.fieldErrors").isEmpty())
                .andExpect(jsonPath("$.timestamp").exists());
    }

    // ---------- helpers ----------

    private Organizer persistOrganizer() {
        Organizer organizer = new Organizer(
                "Ada",
                "Lovelace",
                "ada-" + UUID.randomUUID() + "@example.com",
                "+44 20 7946 0958",
                "Analytical Engines Ltd",
                OrganizerStatus.ACTIVE);
        return organizerRepository.save(organizer);
    }

    private UUID seedEvent(EventStatus status, Instant startsAt) {
        Organizer organizer = persistOrganizer();
        Event event = new Event(
                organizer,
                "Spring Tech Conference",
                "Grand Hall, London",
                startsAt,
                500,
                new BigDecimal("99.00"),
                status);
        return eventRepository.save(event).getId();
    }

    private static Instant future() {
        return Instant.now().plus(Duration.ofDays(60));
    }

    private static Instant past() {
        return Instant.now().minus(Duration.ofDays(1));
    }

    private String cancelBody(String reason) throws Exception {
        return objectMapper.writeValueAsString(Map.of("reason", reason));
    }

    private static String cancelBodyStatic(String reason) {
        return "{\"reason\":\"" + reason + "\"}";
    }

    private String eventJson(
            UUID organizerId,
            String title,
            String venue,
            String startsAt,
            int capacity,
            String ticketPrice,
            String status) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("organizerId", organizerId.toString());
        body.put("title", title);
        body.put("venue", venue);
        body.put("startsAt", startsAt);
        body.put("capacity", capacity);
        body.put("ticketPrice", new BigDecimal(ticketPrice));
        body.put("status", status);
        return objectMapper.writeValueAsString(body);
    }
}
