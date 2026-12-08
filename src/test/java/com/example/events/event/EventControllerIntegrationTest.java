package com.example.events.event;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.events.organizer.Organizer;
import com.example.events.organizer.OrganizerRepository;
import com.example.events.organizer.OrganizerStatus;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EventControllerIntegrationTest {

    private static final Instant EARLY = Instant.parse("2027-01-01T00:00:00Z");
    private static final Instant MIDDLE = Instant.parse("2027-06-01T00:00:00Z");
    private static final Instant LATE = Instant.parse("2027-12-01T00:00:00Z");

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
    void fullCrudLifecycle() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");

        MvcResult created = mockMvc.perform(post("/api/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(
                                organizerId, "Spring Tech Conference", "Grand Hall, London",
                                "2999-05-20T09:00:00Z", 500, "99.00", "DRAFT")))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/events/")))
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.organizerId").value(organizerId.toString()))
                .andExpect(jsonPath("$.title").value("Spring Tech Conference"))
                .andExpect(jsonPath("$.capacity").value(500))
                .andExpect(jsonPath("$.ticketPrice").value(99.00))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.createdAt").exists())
                .andReturn();

        String id = readId(created);

        mockMvc.perform(get("/api/events/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.venue").value("Grand Hall, London"));

        mockMvc.perform(get("/api/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(put("/api/events/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(
                                organizerId, "Spring Tech Conference 2027", "ExCeL, London",
                                "2999-06-10T09:00:00Z", 800, "129.50", "PUBLISHED")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Spring Tech Conference 2027"))
                .andExpect(jsonPath("$.capacity").value(800))
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        mockMvc.perform(delete("/api/events/{id}", id))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/events/{id}", id))
                .andExpect(status().isNotFound());
    }

    @Test
    void createForUnknownOrganizerReturns404() throws Exception {
        mockMvc.perform(post("/api/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(
                                UUID.fromString("11111111-1111-1111-1111-111111111111"),
                                "Spring Tech Conference", "Grand Hall, London",
                                "2999-05-20T09:00:00Z", 500, "99.00", "DRAFT")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value(containsString("Organizer not found")));
    }

    @Test
    void zeroCapacityReturns400WithFieldError() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");

        mockMvc.perform(post("/api/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(
                                organizerId, "Spring Tech Conference", "Grand Hall, London",
                                "2999-05-20T09:00:00Z", 0, "99.00", "DRAFT")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.capacity").value("capacity must be at least 1"));
    }

    @Test
    void capacityAbove100000Returns400WithFieldError() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");

        mockMvc.perform(post("/api/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(
                                organizerId, "Spring Tech Conference", "Grand Hall, London",
                                "2999-05-20T09:00:00Z", 100001, "99.00", "DRAFT")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.capacity").value("capacity must be at most 100000"));
    }

    @Test
    void negativeTicketPriceReturns400WithFieldError() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");

        mockMvc.perform(post("/api/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(
                                organizerId, "Spring Tech Conference", "Grand Hall, London",
                                "2999-05-20T09:00:00Z", 500, "-1.00", "DRAFT")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.ticketPrice")
                        .value("ticketPrice must not be negative"));
    }

    @Test
    void blankTitleReturns400WithFieldError() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");

        mockMvc.perform(post("/api/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(
                                organizerId, " ", "Grand Hall, London",
                                "2999-05-20T09:00:00Z", 500, "99.00", "DRAFT")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.title").value("title is required"));
    }

    @Test
    void pastStartsAtReturns400WithFieldError() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");

        mockMvc.perform(post("/api/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(
                                organizerId, "Spring Tech Conference", "Grand Hall, London",
                                "2000-01-01T09:00:00Z", 500, "99.00", "DRAFT")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.startsAt").value("startsAt must be in the future"));
    }

    @Test
    void invalidStatusReturns400MalformedBody() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");

        mockMvc.perform(post("/api/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(
                                organizerId, "Spring Tech Conference", "Grand Hall, London",
                                "2999-05-20T09:00:00Z", 500, "99.00", "UNKNOWN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Malformed request body"));
    }

    @Test
    void getUnknownEventReturns404() throws Exception {
        mockMvc.perform(get("/api/events/{id}", "11111111-1111-1111-1111-111111111111"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(containsString("Event not found")));
    }

    @Test
    void listFiltersByOrganizer() throws Exception {
        UUID adaId = persistOrganizer("ada@example.com");
        UUID graceId = persistOrganizer("grace@example.com");

        createEvent(adaId, "Spring Tech Conference", 500);
        createEvent(graceId, "Autumn Makers Fair", 200);

        mockMvc.perform(get("/api/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        mockMvc.perform(get("/api/events").param("organizerId", adaId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].organizerId").value(adaId.toString()));
    }

    @Test
    void updateCanMoveEventToAnotherOrganizer() throws Exception {
        UUID adaId = persistOrganizer("ada@example.com");
        UUID graceId = persistOrganizer("grace@example.com");
        String id = createEvent(adaId, "Spring Tech Conference", 500);

        mockMvc.perform(put("/api/events/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(
                                graceId, "Spring Tech Conference", "ExCeL, London",
                                "2999-06-10T09:00:00Z", 800, "129.50", "PUBLISHED")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.organizerId").value(graceId.toString()))
                .andExpect(jsonPath("$.status").value("PUBLISHED"));
    }

    @Test
    void filtersByOrganizerIdAlone() throws Exception {
        UUID adaId = persistOrganizer("ada@example.com");
        UUID graceId = persistOrganizer("grace@example.com");

        seedEvent(adaId, "Ada Conference", EARLY, 100, "10.00", EventStatus.PUBLISHED);
        seedEvent(graceId, "Grace Conference", MIDDLE, 100, "10.00", EventStatus.PUBLISHED);

        mockMvc.perform(get("/api/events").param("organizerId", adaId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].title").value("Ada Conference"));
    }

    @Test
    void filtersByStatusAlone() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");

        seedEvent(organizerId, "Draft Conference", EARLY, 100, "10.00", EventStatus.DRAFT);
        seedEvent(organizerId, "Published Conference", MIDDLE, 100, "10.00", EventStatus.PUBLISHED);

        mockMvc.perform(get("/api/events").param("status", "PUBLISHED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].title").value("Published Conference"));
    }

    @Test
    void filtersByFromAlone() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");

        seedEvent(organizerId, "Early Conference", EARLY, 100, "10.00", EventStatus.PUBLISHED);
        seedEvent(organizerId, "Middle Conference", MIDDLE, 100, "10.00", EventStatus.PUBLISHED);
        seedEvent(organizerId, "Late Conference", LATE, 100, "10.00", EventStatus.PUBLISHED);

        mockMvc.perform(get("/api/events").param("from", MIDDLE.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].title").value("Middle Conference"))
                .andExpect(jsonPath("$[1].title").value("Late Conference"));
    }

    @Test
    void filtersByToAlone() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");

        seedEvent(organizerId, "Early Conference", EARLY, 100, "10.00", EventStatus.PUBLISHED);
        seedEvent(organizerId, "Middle Conference", MIDDLE, 100, "10.00", EventStatus.PUBLISHED);
        seedEvent(organizerId, "Late Conference", LATE, 100, "10.00", EventStatus.PUBLISHED);

        mockMvc.perform(get("/api/events").param("to", MIDDLE.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].title").value("Early Conference"))
                .andExpect(jsonPath("$[1].title").value("Middle Conference"));
    }

    @Test
    void combinesAllFilters() throws Exception {
        UUID adaId = persistOrganizer("ada@example.com");
        UUID graceId = persistOrganizer("grace@example.com");

        seedEvent(adaId, "Ada January Published",
                Instant.parse("2027-01-15T00:00:00Z"), 100, "10.00", EventStatus.PUBLISHED);
        seedEvent(adaId, "Ada July Published",
                Instant.parse("2027-07-15T00:00:00Z"), 100, "10.00", EventStatus.PUBLISHED);
        seedEvent(adaId, "Ada July Draft",
                Instant.parse("2027-07-16T00:00:00Z"), 100, "10.00", EventStatus.DRAFT);
        seedEvent(graceId, "Grace July Published",
                Instant.parse("2027-07-17T00:00:00Z"), 100, "10.00", EventStatus.PUBLISHED);

        mockMvc.perform(get("/api/events")
                        .param("organizerId", adaId.toString())
                        .param("status", "PUBLISHED")
                        .param("from", "2027-06-01T00:00:00Z")
                        .param("to", "2027-08-01T00:00:00Z"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].title").value("Ada July Published"));
    }

    @Test
    void emptyFilterResultReturns200WithEmptyArray() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        seedEvent(organizerId, "Published Conference", MIDDLE, 100, "10.00", EventStatus.PUBLISHED);

        mockMvc.perform(get("/api/events").param("status", "COMPLETED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void fromAndToBoundsAreInclusive() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");

        seedEvent(organizerId, "Before Window", EARLY, 100, "10.00", EventStatus.PUBLISHED);
        seedEvent(organizerId, "On From Boundary", MIDDLE, 100, "10.00", EventStatus.PUBLISHED);
        seedEvent(organizerId, "On To Boundary", LATE, 100, "10.00", EventStatus.PUBLISHED);
        seedEvent(organizerId, "After Window",
                Instant.parse("2028-01-01T00:00:00Z"), 100, "10.00", EventStatus.PUBLISHED);

        mockMvc.perform(get("/api/events")
                        .param("from", MIDDLE.toString())
                        .param("to", LATE.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].title").value("On From Boundary"))
                .andExpect(jsonPath("$[1].title").value("On To Boundary"));
    }

    @Test
    void ordersByStartsAtThenIdWithStableRepeatedCalls() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");

        seedEvent(organizerId, "Late Conference", LATE, 100, "10.00", EventStatus.PUBLISHED);
        seedEvent(organizerId, "Tied Conference A", MIDDLE, 100, "10.00", EventStatus.PUBLISHED);
        seedEvent(organizerId, "Tied Conference B", MIDDLE, 100, "10.00", EventStatus.PUBLISHED);
        seedEvent(organizerId, "Early Conference", EARLY, 100, "10.00", EventStatus.PUBLISHED);

        MvcResult first = mockMvc.perform(get("/api/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(4)))
                .andExpect(jsonPath("$[0].title").value("Early Conference"))
                .andExpect(jsonPath("$[3].title").value("Late Conference"))
                .andReturn();

        MvcResult second = mockMvc.perform(get("/api/events"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = objectMapper.readTree(first.getResponse().getContentAsString());
        assertTrue(body.get(1).get("startsAt").asText().equals(body.get(2).get("startsAt").asText()),
                "the two tied events should be adjacent");

        List<UUID> tiedIdsInIdOrder = eventRepository
                .findAll(Sort.by(Sort.Direction.ASC, "startsAt")
                        .and(Sort.by(Sort.Direction.ASC, "id")))
                .stream()
                .filter(event -> MIDDLE.equals(event.getStartsAt()))
                .map(Event::getId)
                .toList();
        assertEquals(2, tiedIdsInIdOrder.size());
        assertEquals(tiedIdsInIdOrder.get(0).toString(), body.get(1).get("id").asText(),
                "events sharing a startsAt should come back in the same ascending id order");
        assertEquals(tiedIdsInIdOrder.get(1).toString(), body.get(2).get("id").asText(),
                "events sharing a startsAt should come back in the same ascending id order");
        assertEquals(
                first.getResponse().getContentAsString(),
                second.getResponse().getContentAsString(),
                "repeated calls should return the same order");
    }

    @Test
    void fromAfterToReturns400() throws Exception {
        mockMvc.perform(get("/api/events")
                        .param("from", LATE.toString())
                        .param("to", EARLY.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("from must not be after to"))
                .andExpect(jsonPath("$.fieldErrors").isEmpty());
    }

    @Test
    void invalidStatusQueryParameterReturns400() throws Exception {
        mockMvc.perform(get("/api/events").param("status", "UNKNOWN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Invalid value for query parameter: status"))
                .andExpect(jsonPath("$.fieldErrors").isEmpty());
    }

    @Test
    void malformedFromQueryParameterReturns400() throws Exception {
        mockMvc.perform(get("/api/events").param("from", "not-an-instant"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid value for query parameter: from"))
                .andExpect(jsonPath("$.fieldErrors").isEmpty());
    }

    @Test
    void malformedToQueryParameterReturns400() throws Exception {
        mockMvc.perform(get("/api/events").param("to", "not-an-instant"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid value for query parameter: to"))
                .andExpect(jsonPath("$.fieldErrors").isEmpty());
    }

    @Test
    void malformedOrganizerIdQueryParameterReturns400() throws Exception {
        mockMvc.perform(get("/api/events").param("organizerId", "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Invalid value for query parameter: organizerId"))
                .andExpect(jsonPath("$.fieldErrors").isEmpty());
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

    private String createEvent(UUID organizerId, String title, int capacity) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(
                                organizerId, title, "Grand Hall, London",
                                "2999-05-20T09:00:00Z", capacity, "99.00", "DRAFT")))
                .andExpect(status().isCreated())
                .andReturn();
        return readId(result);
    }

    private Event seedEvent(
            UUID organizerId,
            String title,
            Instant startsAt,
            int capacity,
            String ticketPrice,
            EventStatus status) {
        Organizer organizer = organizerRepository.findById(organizerId).orElseThrow();
        Event event = new Event(
                organizer,
                title,
                "Grand Hall, London",
                startsAt,
                capacity,
                new BigDecimal(ticketPrice),
                status);
        return eventRepository.save(event);
    }

    private String readId(MvcResult result) throws Exception {
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.get("id").asText();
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
