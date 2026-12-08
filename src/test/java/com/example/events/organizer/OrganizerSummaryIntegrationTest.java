package com.example.events.organizer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.events.event.Event;
import com.example.events.event.EventRepository;
import com.example.events.event.EventStatus;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OrganizerSummaryIntegrationTest {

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
    void summaryReflectsPersistedPortfolio() throws Exception {
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        UUID organizerId = persistOrganizer("ada@example.com", "Analytical Engines Ltd");
        UUID otherOrganizerId = persistOrganizer("grace@example.com", "Other Engines Ltd");

        seedEvent(organizerId, "Draft Conference",
                now.plus(10, ChronoUnit.DAYS), 500, "100.00", EventStatus.DRAFT);
        seedEvent(organizerId, "Published One",
                now.plus(1, ChronoUnit.DAYS), 400, "90.00", EventStatus.PUBLISHED);
        seedEvent(organizerId, "Published Two",
                now.plus(2, ChronoUnit.DAYS), 300, "80.00", EventStatus.PUBLISHED);
        seedEvent(organizerId, "Sold Out Conference",
                now.plus(3, ChronoUnit.DAYS), 100, "75.00", EventStatus.SOLD_OUT);
        seedEvent(otherOrganizerId, "Other Conference",
                now.plus(1, ChronoUnit.DAYS), 9999, "999.00", EventStatus.PUBLISHED);

        Instant expectedNextEventAt = now.plus(1, ChronoUnit.DAYS);

        MvcResult result = mockMvc.perform(
                        get("/api/organizers/{id}/summary", organizerId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.organizerId").value(organizerId.toString()))
                .andExpect(jsonPath("$.organizationName").value("Analytical Engines Ltd"))
                .andExpect(jsonPath("$.totalEvents").value(4))
                .andExpect(jsonPath("$.statusCounts.DRAFT").value(1))
                .andExpect(jsonPath("$.statusCounts.PUBLISHED").value(2))
                .andExpect(jsonPath("$.statusCounts.SOLD_OUT").value(1))
                .andExpect(jsonPath("$.statusCounts.CANCELLED").value(0))
                .andExpect(jsonPath("$.statusCounts.COMPLETED").value(0))
                .andExpect(jsonPath("$.totalCapacity").value(1300))
                .andExpect(jsonPath("$.upcomingEvents").value(3))
                .andExpect(jsonPath("$.averageTicketPrice").value(86.25))
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertEquals(expectedNextEventAt,
                objectMapper.convertValue(body.get("nextEventAt"), Instant.class));

        assertStatusCountKeyOrder(result);
    }

    @Test
    void summaryForOrganizerWithoutEventsReturnsZeros() throws Exception {
        UUID organizerId = persistOrganizer("empty@example.com", "Empty Engines Ltd");

        MvcResult result = mockMvc.perform(
                        get("/api/organizers/{id}/summary", organizerId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.organizerId").value(organizerId.toString()))
                .andExpect(jsonPath("$.totalEvents").value(0))
                .andExpect(jsonPath("$.statusCounts.DRAFT").value(0))
                .andExpect(jsonPath("$.statusCounts.PUBLISHED").value(0))
                .andExpect(jsonPath("$.statusCounts.SOLD_OUT").value(0))
                .andExpect(jsonPath("$.statusCounts.CANCELLED").value(0))
                .andExpect(jsonPath("$.statusCounts.COMPLETED").value(0))
                .andExpect(jsonPath("$.totalCapacity").value(0))
                .andExpect(jsonPath("$.upcomingEvents").value(0))
                .andExpect(jsonPath("$.averageTicketPrice").value(0.00))
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertNull(objectMapper.convertValue(body.get("nextEventAt"), Instant.class));

        assertStatusCountKeyOrder(result);
    }

    @Test
    void averageTicketPriceIsRoundedHalfUpToTwoDecimals() throws Exception {
        Instant startsAt = Instant.now().plus(30, ChronoUnit.DAYS);
        UUID organizerId = persistOrganizer("ada@example.com", "Analytical Engines Ltd");

        seedEvent(organizerId, "First Conference", startsAt, 100, "10.00", EventStatus.PUBLISHED);
        seedEvent(organizerId, "Second Conference",
                startsAt.plus(1, ChronoUnit.DAYS), 100, "10.01", EventStatus.PUBLISHED);

        mockMvc.perform(get("/api/organizers/{id}/summary", organizerId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEvents").value(2))
                .andExpect(jsonPath("$.averageTicketPrice").value(10.01));
    }

    @Test
    void upcomingCountsAndNextEventIgnoreStartedAndNonUpcomingStatuses() throws Exception {
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        UUID organizerId = persistOrganizer("ada@example.com", "Analytical Engines Ltd");
        Instant firstUpcoming = now.plus(1, ChronoUnit.HOURS);

        seedEvent(organizerId, "Starting Now", now, 100, "10.00", EventStatus.PUBLISHED);
        seedEvent(organizerId, "Already Started",
                now.minus(1, ChronoUnit.HOURS), 100, "10.00", EventStatus.PUBLISHED);
        seedEvent(organizerId, "First Upcoming",
                firstUpcoming, 100, "10.00", EventStatus.PUBLISHED);
        seedEvent(organizerId, "Second Upcoming",
                now.plus(2, ChronoUnit.HOURS), 100, "10.00", EventStatus.SOLD_OUT);
        seedEvent(organizerId, "Draft Conference",
                now.plus(3, ChronoUnit.HOURS), 100, "10.00", EventStatus.DRAFT);
        seedEvent(organizerId, "Cancelled Conference",
                now.plus(4, ChronoUnit.HOURS), 100, "10.00", EventStatus.CANCELLED);
        seedEvent(organizerId, "Completed Conference",
                now.plus(5, ChronoUnit.HOURS), 100, "10.00", EventStatus.COMPLETED);

        MvcResult result = mockMvc.perform(get("/api/organizers/{id}/summary", organizerId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEvents").value(7))
                .andExpect(jsonPath("$.upcomingEvents").value(2))
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertEquals(firstUpcoming,
                objectMapper.convertValue(body.get("nextEventAt"), Instant.class));
    }

    @Test
    void summaryForUnknownOrganizerReturns404() throws Exception {
        UUID unknownId = UUID.fromString("11111111-1111-1111-1111-111111111111");

        mockMvc.perform(get("/api/organizers/{id}/summary", unknownId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Organizer not found: " + unknownId))
                .andExpect(jsonPath("$.fieldErrors").isEmpty());
    }

    private void assertStatusCountKeyOrder(MvcResult result) throws Exception {
        String body = result.getResponse().getContentAsString();
        int previousIndex = -1;

        for (EventStatus status : EventStatus.values()) {
            int index = body.indexOf("\"" + status.name() + "\"");
            assertTrue(index > previousIndex,
                    "statusCounts is missing or reorders " + status);
            previousIndex = index;
        }
    }

    private UUID persistOrganizer(String email, String organizationName) {
        Organizer organizer = new Organizer(
                "Ada",
                "Lovelace",
                email,
                "+44 20 7946 0958",
                organizationName,
                OrganizerStatus.ACTIVE);
        return organizerRepository.save(organizer).getId();
    }

    private void seedEvent(
            UUID organizerId,
            String title,
            Instant startsAt,
            int capacity,
            String ticketPrice,
            EventStatus status) {
        Organizer organizer = organizerRepository.findById(organizerId).orElseThrow();
        eventRepository.save(new Event(
                organizer,
                title,
                "Grand Hall, London",
                startsAt,
                capacity,
                new BigDecimal(ticketPrice),
                status));
    }
}
