package com.example.events.event;

import static org.hamcrest.Matchers.anEmptyMap;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.events.organizer.Organizer;
import com.example.events.organizer.OrganizerRepository;
import com.example.events.organizer.OrganizerStatus;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EventSearchAndSummaryIntegrationTest {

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
    void unfilteredSearchReturnsAllEventsOrderedByStartsAt() throws Exception {
        Organizer ada = persistOrganizer("ada@example.com", "Analytical Engines Ltd");
        Organizer grace = persistOrganizer("grace@example.com", "Grace Hopper Labs");

        persistEvent(ada, "Ada January", Instant.parse("2027-01-10T10:00:00Z"), 100,
                "10.00", EventStatus.DRAFT);
        persistEvent(grace, "Grace February", Instant.parse("2027-02-10T10:00:00Z"), 100,
                "20.00", EventStatus.PUBLISHED);
        persistEvent(ada, "Ada March", Instant.parse("2027-03-10T10:00:00Z"), 100,
                "30.00", EventStatus.PUBLISHED);
        persistEvent(ada, "Ada June", Instant.parse("2027-06-10T10:00:00Z"), 100,
                "40.00", EventStatus.PUBLISHED);
        persistEvent(ada, "Ada September", Instant.parse("2027-09-10T10:00:00Z"), 100,
                "50.00", EventStatus.CANCELLED);

        mockMvc.perform(get("/api/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)))
                .andExpect(jsonPath("$[0].title").value("Ada January"))
                .andExpect(jsonPath("$[1].title").value("Grace February"))
                .andExpect(jsonPath("$[2].title").value("Ada March"))
                .andExpect(jsonPath("$[3].title").value("Ada June"))
                .andExpect(jsonPath("$[4].title").value("Ada September"));
    }

    @Test
    void organizerIdFilterAloneReturnsOnlyThatOrganizersEvents() throws Exception {
        Organizer ada = persistOrganizer("ada@example.com", "Analytical Engines Ltd");
        Organizer grace = persistOrganizer("grace@example.com", "Grace Hopper Labs");

        persistEvent(ada, "Ada Event One", Instant.parse("2027-01-10T10:00:00Z"), 100,
                "10.00", EventStatus.DRAFT);
        persistEvent(grace, "Grace Event", Instant.parse("2027-02-10T10:00:00Z"), 100,
                "20.00", EventStatus.PUBLISHED);
        persistEvent(ada, "Ada Event Two", Instant.parse("2027-03-10T10:00:00Z"), 100,
                "30.00", EventStatus.PUBLISHED);

        mockMvc.perform(get("/api/events").param("organizerId", ada.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].title").value("Ada Event One"))
                .andExpect(jsonPath("$[1].title").value("Ada Event Two"));
    }

    @Test
    void statusFilterAloneReturnsOnlyMatchingStatus() throws Exception {
        Organizer ada = persistOrganizer("ada@example.com", "Analytical Engines Ltd");
        Organizer grace = persistOrganizer("grace@example.com", "Grace Hopper Labs");

        persistEvent(ada, "Ada Draft", Instant.parse("2027-01-10T10:00:00Z"), 100,
                "10.00", EventStatus.DRAFT);
        persistEvent(grace, "Grace Published", Instant.parse("2027-02-10T10:00:00Z"), 100,
                "20.00", EventStatus.PUBLISHED);
        persistEvent(ada, "Ada Published", Instant.parse("2027-03-10T10:00:00Z"), 100,
                "30.00", EventStatus.PUBLISHED);

        mockMvc.perform(get("/api/events").param("status", "PUBLISHED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].title").value("Grace Published"))
                .andExpect(jsonPath("$[1].title").value("Ada Published"));
    }

    @Test
    void fromAndToFiltersAreInclusive() throws Exception {
        Organizer ada = persistOrganizer("ada@example.com", "Analytical Engines Ltd");
        Organizer grace = persistOrganizer("grace@example.com", "Grace Hopper Labs");

        persistEvent(ada, "Ada January", Instant.parse("2027-01-10T10:00:00Z"), 100,
                "10.00", EventStatus.DRAFT);
        persistEvent(grace, "Grace March", Instant.parse("2027-03-10T10:00:00Z"), 100,
                "20.00", EventStatus.PUBLISHED);
        persistEvent(ada, "Ada June", Instant.parse("2027-06-10T10:00:00Z"), 100,
                "30.00", EventStatus.PUBLISHED);
        persistEvent(ada, "Ada September", Instant.parse("2027-09-10T10:00:00Z"), 100,
                "40.00", EventStatus.CANCELLED);

        mockMvc.perform(get("/api/events")
                        .param("from", "2027-03-10T10:00:00Z"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].title").value("Grace March"))
                .andExpect(jsonPath("$[1].title").value("Ada June"))
                .andExpect(jsonPath("$[2].title").value("Ada September"));

        mockMvc.perform(get("/api/events")
                        .param("to", "2027-03-10T10:00:00Z"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].title").value("Ada January"))
                .andExpect(jsonPath("$[1].title").value("Grace March"));
    }

    @Test
    void allFiltersCanBeCombinedAndEmptyResultReturnsEmptyArray() throws Exception {
        Organizer ada = persistOrganizer("ada@example.com", "Analytical Engines Ltd");
        Organizer grace = persistOrganizer("grace@example.com", "Grace Hopper Labs");

        persistEvent(ada, "Ada Draft", Instant.parse("2027-02-10T10:00:00Z"), 100,
                "10.00", EventStatus.DRAFT);
        persistEvent(ada, "Ada Published Before", Instant.parse("2027-01-10T10:00:00Z"), 100,
                "20.00", EventStatus.PUBLISHED);
        persistEvent(ada, "Ada Published In Range", Instant.parse("2027-03-10T10:00:00Z"), 100,
                "30.00", EventStatus.PUBLISHED);
        persistEvent(ada, "Ada Published After", Instant.parse("2027-09-10T10:00:00Z"), 100,
                "40.00", EventStatus.PUBLISHED);
        persistEvent(grace, "Grace Published", Instant.parse("2027-03-15T10:00:00Z"), 100,
                "50.00", EventStatus.PUBLISHED);

        mockMvc.perform(get("/api/events")
                        .param("organizerId", ada.getId().toString())
                        .param("status", "PUBLISHED")
                        .param("from", "2027-02-01T00:00:00Z")
                        .param("to", "2027-07-01T00:00:00Z"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].title").value("Ada Published In Range"));

        mockMvc.perform(get("/api/events")
                        .param("organizerId", grace.getId().toString())
                        .param("status", "DRAFT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void sameStartsAtIsOrderedDeterministicallyById() throws Exception {
        Organizer ada = persistOrganizer("ada@example.com", "Analytical Engines Ltd");
        Instant sameStart = Instant.parse("2027-04-10T18:00:00Z");

        persistEvent(ada, "First Or Second", sameStart, 100, "10.00", EventStatus.PUBLISHED);
        persistEvent(ada, "First Or Second", sameStart, 100, "20.00", EventStatus.PUBLISHED);

        MvcResult firstCall = mockMvc.perform(get("/api/events"))
                .andExpect(status().isOk())
                .andReturn();
        MvcResult secondCall = mockMvc.perform(get("/api/events"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode firstBody = objectMapper.readTree(firstCall.getResponse().getContentAsString());
        JsonNode secondBody = objectMapper.readTree(secondCall.getResponse().getContentAsString());
        assertEquals(2, firstBody.size());
        assertEquals(firstBody, secondBody);

        List<String> ids = new ArrayList<>();
        firstBody.forEach(node -> ids.add(node.get("id").asText()));
        List<String> sortedIds = new ArrayList<>(ids);
        sortedIds.sort(Comparator.naturalOrder());
        assertEquals(sortedIds, ids);
    }

    @Test
    void invalidStatusQueryParameterReturns400WithoutFieldErrors() throws Exception {
        mockMvc.perform(get("/api/events").param("status", "UNKNOWN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message")
                        .value("Invalid value for query parameter: status"))
                .andExpect(jsonPath("$.fieldErrors", anEmptyMap()));
    }

    @Test
    void malformedInstantQueryParametersReturn400WithoutFieldErrors() throws Exception {
        mockMvc.perform(get("/api/events").param("from", "not-an-instant"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message")
                        .value("Invalid value for query parameter: from"))
                .andExpect(jsonPath("$.fieldErrors", anEmptyMap()));

        mockMvc.perform(get("/api/events").param("to", "2027-13-99T99:99:99Z"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message")
                        .value("Invalid value for query parameter: to"))
                .andExpect(jsonPath("$.fieldErrors", anEmptyMap()));
    }

    @Test
    void fromAfterToReturns400() throws Exception {
        mockMvc.perform(get("/api/events")
                        .param("from", "2027-06-01T00:00:00Z")
                        .param("to", "2027-01-01T00:00:00Z"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("from must not be after to"))
                .andExpect(jsonPath("$.fieldErrors", anEmptyMap()));
    }

    @Test
    void summaryAggregatesCountsCapacityAverageAndNextEvent() throws Exception {
        Organizer organizer = persistOrganizer("ada@example.com", "Analytical Engines Ltd");
        Instant now = Instant.now();
        Instant nextStart = now.plusSeconds(5 * 24 * 3600L);

        persistEvent(organizer, "Draft Future", now.plusSeconds(10 * 24 * 3600L), 100,
                "50.00", EventStatus.DRAFT);
        persistEvent(organizer, "Published Future", now.plusSeconds(10 * 24 * 3600L), 200,
                "80.00", EventStatus.PUBLISHED);
        persistEvent(organizer, "Published Past", now.minusSeconds(3600), 50,
                "40.00", EventStatus.PUBLISHED);
        persistEvent(organizer, "Sold Out Future", nextStart, 300,
                "120.00", EventStatus.SOLD_OUT);
        persistEvent(organizer, "Cancelled Future", now.plusSeconds(2 * 24 * 3600L), 100,
                "60.00", EventStatus.CANCELLED);
        persistEvent(organizer, "Completed Past", now.minusSeconds(2 * 24 * 3600L), 50,
                "30.00", EventStatus.COMPLETED);

        MvcResult result = mockMvc.perform(
                        get("/api/organizers/{id}/summary", organizer.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.organizerId").value(organizer.getId().toString()))
                .andExpect(jsonPath("$.organizationName").value("Analytical Engines Ltd"))
                .andExpect(jsonPath("$.totalEvents").value(6))
                .andExpect(jsonPath("$.statusCounts.DRAFT").value(1))
                .andExpect(jsonPath("$.statusCounts.PUBLISHED").value(2))
                .andExpect(jsonPath("$.statusCounts.SOLD_OUT").value(1))
                .andExpect(jsonPath("$.statusCounts.CANCELLED").value(1))
                .andExpect(jsonPath("$.statusCounts.COMPLETED").value(1))
                .andExpect(jsonPath("$.totalCapacity").value(800))
                .andExpect(jsonPath("$.upcomingEvents").value(2))
                .andExpect(jsonPath("$.averageTicketPrice").value(63.33))
                .andExpect(jsonPath("$.nextEventAt").value(nextStart.toString()))
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        List<String> statusKeys = new ArrayList<>();
        body.get("statusCounts").fieldNames().forEachRemaining(statusKeys::add);
        assertEquals(
                List.of("DRAFT", "PUBLISHED", "SOLD_OUT", "CANCELLED", "COMPLETED"),
                statusKeys);
    }

    @Test
    void summaryForOrganizerWithNoEventsReturnsZeroValues() throws Exception {
        Organizer organizer = persistOrganizer("grace@example.com", "Grace Hopper Labs");

        mockMvc.perform(get("/api/organizers/{id}/summary", organizer.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.organizerId").value(organizer.getId().toString()))
                .andExpect(jsonPath("$.organizationName").value("Grace Hopper Labs"))
                .andExpect(jsonPath("$.totalEvents").value(0))
                .andExpect(jsonPath("$.statusCounts.DRAFT").value(0))
                .andExpect(jsonPath("$.statusCounts.PUBLISHED").value(0))
                .andExpect(jsonPath("$.statusCounts.SOLD_OUT").value(0))
                .andExpect(jsonPath("$.statusCounts.CANCELLED").value(0))
                .andExpect(jsonPath("$.statusCounts.COMPLETED").value(0))
                .andExpect(jsonPath("$.totalCapacity").value(0))
                .andExpect(jsonPath("$.upcomingEvents").value(0))
                .andExpect(jsonPath("$.averageTicketPrice").value(0.00))
                .andExpect(jsonPath("$.nextEventAt").value(nullValue()));
    }

    @Test
    void upcomingBoundaryUsesStrictlyAfterNowAndEarliestLiveEvent() throws Exception {
        Organizer organizer = persistOrganizer("ada@example.com", "Analytical Engines Ltd");
        Instant now = Instant.now();
        Instant earliestFuture = now.plusSeconds(600);

        persistEvent(organizer, "Published Past", now.minusSeconds(600), 100,
                "10.00", EventStatus.PUBLISHED);
        persistEvent(organizer, "Published Future", earliestFuture, 100,
                "10.00", EventStatus.PUBLISHED);
        persistEvent(organizer, "Sold Out Later", now.plusSeconds(7200), 100,
                "10.00", EventStatus.SOLD_OUT);
        persistEvent(organizer, "Draft Sooner", now.plusSeconds(60), 100,
                "10.00", EventStatus.DRAFT);
        persistEvent(organizer, "Cancelled Sooner", now.plusSeconds(120), 100,
                "10.00", EventStatus.CANCELLED);

        mockMvc.perform(get("/api/organizers/{id}/summary", organizer.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.upcomingEvents").value(2))
                .andExpect(jsonPath("$.nextEventAt").value(earliestFuture.toString()));
    }

    @Test
    void summaryForUnknownOrganizerReturns404() throws Exception {
        String unknown = "11111111-1111-1111-1111-111111111111";

        mockMvc.perform(get("/api/organizers/{id}/summary", unknown))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Organizer not found: " + unknown));
    }

    private Organizer persistOrganizer(String email, String organizationName) {
        return organizerRepository.save(new Organizer(
                "Ada",
                "Lovelace",
                email,
                "+44 20 7946 0958",
                organizationName,
                OrganizerStatus.ACTIVE));
    }

    private Event persistEvent(
            Organizer organizer,
            String title,
            Instant startsAt,
            int capacity,
            String ticketPrice,
            EventStatus status) {
        return eventRepository.save(new Event(
                organizer,
                title,
                "Grand Hall, London",
                startsAt,
                capacity,
                new BigDecimal(ticketPrice),
                status));
    }
}
