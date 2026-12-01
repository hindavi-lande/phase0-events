package com.example.events.organizer;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.events.event.EventRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
class OrganizerControllerIntegrationTest {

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
        MvcResult created = mockMvc.perform(post("/api/organizers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(organizerJson("ada@example.com")))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/organizers/")))
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.firstName").value("Ada"))
                .andExpect(jsonPath("$.email").value("ada@example.com"))
                .andExpect(jsonPath("$.organizationName").value("Analytical Engines Ltd"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn();

        String id = readId(created);

        mockMvc.perform(get("/api/organizers/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.lastName").value("Lovelace"));

        mockMvc.perform(get("/api/organizers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(put("/api/organizers/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(organizerJson("ada.new@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ada.new@example.com"));

        mockMvc.perform(delete("/api/organizers/{id}", id))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/organizers/{id}", id))
                .andExpect(status().isNotFound());
    }

    @Test
    void creatingDuplicateEmailInDifferentCaseReturns409() throws Exception {
        createOrganizer("ada@example.com");

        mockMvc.perform(post("/api/organizers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(organizerJson("ADA@example.com")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value(containsString("already in use")));
    }

    @Test
    void blankFirstNameReturns400WithFieldError() throws Exception {
        String body = """
                {
                  "firstName": " ",
                  "lastName": "Lovelace",
                  "email": "ada@example.com",
                  "phone": "+44 20 7946 0958",
                  "organizationName": "Analytical Engines Ltd",
                  "status": "ACTIVE"
                }
                """;

        mockMvc.perform(post("/api/organizers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.firstName").value("firstName is required"));
    }

    @Test
    void blankOrganizationNameReturns400WithFieldError() throws Exception {
        String body = """
                {
                  "firstName": "Ada",
                  "lastName": "Lovelace",
                  "email": "ada@example.com",
                  "phone": "+44 20 7946 0958",
                  "organizationName": " ",
                  "status": "ACTIVE"
                }
                """;

        mockMvc.perform(post("/api/organizers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.organizationName")
                        .value("organizationName is required"));
    }

    @Test
    void invalidEmailReturns400WithFieldError() throws Exception {
        mockMvc.perform(post("/api/organizers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(organizerJson("not-an-email")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.email").value("email must be a valid address"));
    }

    @Test
    void invalidPhoneReturns400WithFieldError() throws Exception {
        String body = """
                {
                  "firstName": "Ada",
                  "lastName": "Lovelace",
                  "email": "ada@example.com",
                  "phone": "call-me",
                  "organizationName": "Analytical Engines Ltd",
                  "status": "ACTIVE"
                }
                """;

        mockMvc.perform(post("/api/organizers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.phone")
                        .value("phone must be a valid phone number"));
    }

    @Test
    void getUnknownOrganizerReturns404() throws Exception {
        mockMvc.perform(get("/api/organizers/{id}", "11111111-1111-1111-1111-111111111111"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value(containsString("Organizer not found")));
    }

    @Test
    void updateKeepingOwnEmailSucceeds() throws Exception {
        String id = createOrganizer("ada@example.com");

        mockMvc.perform(put("/api/organizers/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(organizerJson("ada@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ada@example.com"));
    }

    @Test
    void updateToAnotherOrganizersEmailReturns409() throws Exception {
        String id = createOrganizer("ada@example.com");
        createOrganizer("grace@example.com");

        mockMvc.perform(put("/api/organizers/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(organizerJson("grace@example.com")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("already in use")));
    }

    @Test
    void deletingOrganizerWithEventsReturns409() throws Exception {
        String organizerId = createOrganizer("ada@example.com");

        mockMvc.perform(post("/api/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "organizerId": "%s",
                                  "title": "Spring Tech Conference",
                                  "venue": "Grand Hall, London",
                                  "startsAt": "2999-05-20T09:00:00Z",
                                  "capacity": 500,
                                  "ticketPrice": 99.00,
                                  "status": "DRAFT"
                                }
                                """.formatted(organizerId)))
                .andExpect(status().isCreated());

        mockMvc.perform(delete("/api/organizers/{id}", organizerId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value(containsString("events")));

        mockMvc.perform(get("/api/organizers/{id}", organizerId))
                .andExpect(status().isOk());
    }

    private String createOrganizer(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/organizers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(organizerJson(email)))
                .andExpect(status().isCreated())
                .andReturn();
        return readId(result);
    }

    private String readId(MvcResult result) throws Exception {
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.get("id").asText();
    }

    private static String organizerJson(String email) {
        return """
                {
                  "firstName": "Ada",
                  "lastName": "Lovelace",
                  "email": "%s",
                  "phone": "+44 20 7946 0958",
                  "organizationName": "Analytical Engines Ltd",
                  "status": "ACTIVE"
                }
                """.formatted(email);
    }
}
