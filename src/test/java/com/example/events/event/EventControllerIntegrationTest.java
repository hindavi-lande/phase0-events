package com.example.events.event;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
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
class EventControllerIntegrationTest {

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
                                "2999-06-10T09:00:00Z", 800, "129.50", "DRAFT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Spring Tech Conference 2027"))
                .andExpect(jsonPath("$.capacity").value(800))
                .andExpect(jsonPath("$.status").value("DRAFT"));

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
                                "2999-06-10T09:00:00Z", 800, "129.50", "DRAFT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.organizerId").value(graceId.toString()))
                .andExpect(jsonPath("$.venue").value("ExCeL, London"))
                .andExpect(jsonPath("$.capacity").value(800))
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    void updateWithDifferentStatusReturns409() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = createEvent(organizerId, "Spring Tech Conference", 500);

        mockMvc.perform(put("/api/events/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(
                                organizerId, "Spring Tech Conference", "Grand Hall, London",
                                "2999-05-20T09:00:00Z", 500, "99.00", "PUBLISHED")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message")
                        .value("Event status can only change through lifecycle endpoints"));
    }

    @Test
    void deletePublishedEventReturns409() throws Exception {
        UUID organizerId = persistOrganizer("ada@example.com");
        String id = createEvent(organizerId, "Spring Tech Conference", 500);

        mockMvc.perform(post("/api/events/{id}/publish", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        mockMvc.perform(delete("/api/events/{id}", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message")
                        .value("Event cannot be deleted in status PUBLISHED"));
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
