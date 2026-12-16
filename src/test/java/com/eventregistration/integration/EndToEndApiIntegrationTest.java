package com.eventregistration.integration;

import com.eventregistration.dto.request.CreateEventRequest;
import com.eventregistration.dto.request.LoginRequest;
import com.eventregistration.dto.request.RegisterRequest;
import com.eventregistration.dto.request.UpdateEventRequest;
import com.eventregistration.model.EventStatus;
import com.eventregistration.model.Registration;
import com.eventregistration.model.Role;
import com.eventregistration.repository.EventRepository;
import com.eventregistration.repository.RegistrationRepository;
import com.eventregistration.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Full-stack MockMvc integration test against live MongoDB Atlas covering
 * authentication, JWT security, role-based access, event CRUD, registrations,
 * organizer dashboard, and OpenAPI docs.
 */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "MONGODB_URI", matches = ".+")
class EndToEndApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private RegistrationRepository registrationRepository;

    @Value("${app.organizer.invite-code:}")
    private String organizerInviteCode;

    @Test
    void fullEndToEndApiFlowAgainstMongoAtlas() throws Exception {
        String runId = UUID.randomUUID().toString();
        List<String> createdUserIds = new ArrayList<>();
        List<String> createdEventIds = new ArrayList<>();

        try {
            // -----------------------------------------------------------------
            // 1. Authentication & Security
            // -----------------------------------------------------------------

            // Password mismatch -> 400
            RegisterRequest mismatchReq = buildRegisterRequest("Mismatch User", "mismatch-" + runId + "@example.com", "Password123!", "Different123!", Role.USER);
            mockMvc.perform(post("/api/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(mismatchReq)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));

            // Successful USER registration -> 201
            String user1Email = "user1-" + runId + "@example.com";
            RegisterRequest user1Req = buildRegisterRequest("User One", user1Email, "Password123!", "Password123!", Role.USER);
            MvcResult user1Result = mockMvc.perform(post("/api/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(user1Req)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.tokenType").value("Bearer"))
                    .andExpect(jsonPath("$.user.role").value("USER"))
                    .andReturn();
            JsonNode user1Json = objectMapper.readTree(user1Result.getResponse().getContentAsString());
            String user1Token = user1Json.get("accessToken").asText();
            String user1Id = user1Json.get("user").get("id").asText();
            createdUserIds.add(user1Id);
            assertNotNull(user1Token);

            // Duplicate email -> 409
            mockMvc.perform(post("/api/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(user1Req)))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.status").value(409));

            // Register two more users for capacity tests
            String user2Token = registerUserAndTrack("User Two", "user2-" + runId + "@example.com", Role.USER, null, createdUserIds);
            String user3Token = registerUserAndTrack("User Three", "user3-" + runId + "@example.com", Role.USER, null, createdUserIds);

            // ORGANIZER registration rejected without valid invite code -> 403
            String org1Email = "org1-" + runId + "@example.com";
            RegisterRequest org1Req = buildRegisterRequest("Org One", org1Email, "Password123!", "Password123!", Role.ORGANIZER);
            mockMvc.perform(post("/api/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .header("X-Organizer-Secret", "wrong-secret")
                            .content(objectMapper.writeValueAsString(org1Req)))
                    .andExpect(status().isForbidden());

            // ORGANIZER registration accepted with valid X-Organizer-Secret header -> 201
            String org1Token = registerUserAndTrack("Org One", org1Email, Role.ORGANIZER, organizerInviteCode, createdUserIds);
            String org2Token = registerUserAndTrack("Org Two", "org2-" + runId + "@example.com", Role.ORGANIZER, organizerInviteCode, createdUserIds);

            // Successful login -> 200
            LoginRequest loginOk = new LoginRequest();
            loginOk.setEmail(user1Email);
            loginOk.setPassword("Password123!");
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(loginOk)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.accessToken").isNotEmpty());

            // Invalid password -> 401
            LoginRequest loginBad = new LoginRequest();
            loginBad.setEmail(user1Email);
            loginBad.setPassword("WrongPass999!");
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(loginBad)))
                    .andExpect(status().isUnauthorized());

            // Missing token on protected endpoint -> 401
            mockMvc.perform(get("/api/registrations/my"))
                    .andExpect(status().isUnauthorized());

            // Invalid JWT token -> 401
            mockMvc.perform(get("/api/registrations/my")
                            .header("Authorization", "Bearer invalid.jwt.token"))
                    .andExpect(status().isUnauthorized());

            // Role restriction: USER calling POST /api/events -> 403
            CreateEventRequest sampleEvent = buildCreateEventRequest("Blocked Event " + runId, 10);
            mockMvc.perform(post("/api/events")
                            .header("Authorization", "Bearer " + user1Token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(sampleEvent)))
                    .andExpect(status().isForbidden());

            // -----------------------------------------------------------------
            // 2. Events CRUD & Validation
            // -----------------------------------------------------------------

            // Invalid capacity (0) -> 400
            CreateEventRequest zeroCapReq = buildCreateEventRequest("Invalid Cap " + runId, 0);
            mockMvc.perform(post("/api/events")
                            .header("Authorization", "Bearer " + org1Token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(zeroCapReq)))
                    .andExpect(status().isBadRequest());

            // ORGANIZER creates main event with capacity = 2 -> 201
            String mainEventId = createEventAndTrack(org1Token, "E2E Summit " + runId, 2, createdEventIds);

            // Role restriction: ORGANIZER calling POST /api/registrations/{id} -> 403
            mockMvc.perform(post("/api/registrations/" + mainEventId)
                            .header("Authorization", "Bearer " + org1Token))
                    .andExpect(status().isForbidden());

            // Public GET /api/events and GET /api/events/{id} -> 200
            mockMvc.perform(get("/api/events"))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/api/events/" + mainEventId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("OPEN"))
                    .andExpect(jsonPath("$.availableSeats").value(2))
                    .andExpect(jsonPath("$.maximumCapacity").value(2));

            // PUT /api/events/{id} by owner -> 200
            UpdateEventRequest updateReq = buildUpdateEventRequest("E2E Summit Updated " + runId, 2, EventStatus.OPEN);
            mockMvc.perform(put("/api/events/" + mainEventId)
                            .header("Authorization", "Bearer " + org1Token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(updateReq)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.eventName").value("E2E Summit Updated " + runId));

            // PUT /api/events/{id} by non-owner organizer -> 403
            mockMvc.perform(put("/api/events/" + mainEventId)
                            .header("Authorization", "Bearer " + org2Token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(updateReq)))
                    .andExpect(status().isForbidden());

            // Create and DELETE an event with 0 registrations -> 204
            String deletableEventId = createEventAndTrack(org1Token, "Deletable Event " + runId, 5, createdEventIds);
            mockMvc.perform(delete("/api/events/" + deletableEventId)
                            .header("Authorization", "Bearer " + org1Token))
                    .andExpect(status().isNoContent());

            // Create a CANCELLED event for registration rejection test
            String cancelledEventId = createEventAndTrack(org1Token, "Cancelled Event " + runId, 5, createdEventIds);
            UpdateEventRequest cancelReq = buildUpdateEventRequest("Cancelled Event " + runId, 5, EventStatus.CANCELLED);
            mockMvc.perform(put("/api/events/" + cancelledEventId)
                            .header("Authorization", "Bearer " + org1Token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(cancelReq)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CANCELLED"));

            // -----------------------------------------------------------------
            // 3. Registrations & Capacity Enforcement
            // -----------------------------------------------------------------

            // USER 1 registers for main event (seat 1 of 2) -> 201
            mockMvc.perform(post("/api/registrations/" + mainEventId)
                            .header("Authorization", "Bearer " + user1Token))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.eventId").value(mainEventId))
                    .andExpect(jsonPath("$.registrationStatus").value("CONFIRMED"));

            // Verify availableSeats decremented to 1
            mockMvc.perform(get("/api/events/" + mainEventId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.currentRegistrations").value(1))
                    .andExpect(jsonPath("$.availableSeats").value(1))
                    .andExpect(jsonPath("$.status").value("OPEN"));

            // Duplicate registration by USER 1 -> 409
            mockMvc.perform(post("/api/registrations/" + mainEventId)
                            .header("Authorization", "Bearer " + user1Token))
                    .andExpect(status().isConflict());

            // DELETE event with active registrations -> 409 Conflict
            mockMvc.perform(delete("/api/events/" + mainEventId)
                            .header("Authorization", "Bearer " + org1Token))
                    .andExpect(status().isConflict());

            // USER 2 registers for last seat (seat 2 of 2) -> 201 and event becomes FULL
            mockMvc.perform(post("/api/registrations/" + mainEventId)
                            .header("Authorization", "Bearer " + user2Token))
                    .andExpect(status().isCreated());

            mockMvc.perform(get("/api/events/" + mainEventId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.currentRegistrations").value(2))
                    .andExpect(jsonPath("$.availableSeats").value(0))
                    .andExpect(jsonPath("$.status").value("FULL"));

            // USER 3 attempts registration on FULL event -> 409
            mockMvc.perform(post("/api/registrations/" + mainEventId)
                            .header("Authorization", "Bearer " + user3Token))
                    .andExpect(status().isConflict());

            // USER 3 attempts registration on CANCELLED event -> 409
            mockMvc.perform(post("/api/registrations/" + cancelledEventId)
                            .header("Authorization", "Bearer " + user3Token))
                    .andExpect(status().isConflict());

            // GET /api/registrations/my -> 200 with user1's registrations only
            mockMvc.perform(get("/api/registrations/my")
                            .header("Authorization", "Bearer " + user1Token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].eventId").value(mainEventId));

            mockMvc.perform(get("/api/registrations/my")
                            .header("Authorization", "Bearer " + user3Token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(0)));

            // -----------------------------------------------------------------
            // 4. Organizer Endpoints & Ownership Restrictions
            // -----------------------------------------------------------------

            // Owning organizer gets 200 on all organizer endpoints
            mockMvc.perform(get("/api/registrations/event/" + mainEventId)
                            .header("Authorization", "Bearer " + org1Token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(2)));

            mockMvc.perform(get("/api/organizer/events")
                            .header("Authorization", "Bearer " + org1Token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(2)));

            mockMvc.perform(get("/api/organizer/dashboard")
                            .header("Authorization", "Bearer " + org1Token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalEvents").value(2))
                    .andExpect(jsonPath("$.fullEvents").value(1))
                    .andExpect(jsonPath("$.cancelledEvents").value(1))
                    .andExpect(jsonPath("$.totalRegistrations").value(2));

            mockMvc.perform(get("/api/organizer/events/" + mainEventId + "/registrations")
                            .header("Authorization", "Bearer " + org1Token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(2)));

            // Non-owning organizer gets 403 for org1's event registrations
            mockMvc.perform(get("/api/registrations/event/" + mainEventId)
                            .header("Authorization", "Bearer " + org2Token))
                    .andExpect(status().isForbidden());

            mockMvc.perform(get("/api/organizer/events/" + mainEventId + "/registrations")
                            .header("Authorization", "Bearer " + org2Token))
                    .andExpect(status().isForbidden());

            // Regular USER gets 403 on all organizer endpoints
            mockMvc.perform(get("/api/registrations/event/" + mainEventId)
                            .header("Authorization", "Bearer " + user1Token))
                    .andExpect(status().isForbidden());

            mockMvc.perform(get("/api/organizer/events")
                            .header("Authorization", "Bearer " + user1Token))
                    .andExpect(status().isForbidden());

            mockMvc.perform(get("/api/organizer/dashboard")
                            .header("Authorization", "Bearer " + user1Token))
                    .andExpect(status().isForbidden());

            mockMvc.perform(get("/api/organizer/events/" + mainEventId + "/registrations")
                            .header("Authorization", "Bearer " + user1Token))
                    .andExpect(status().isForbidden());

            // -----------------------------------------------------------------
            // 5. Swagger / OpenAPI Docs
            // -----------------------------------------------------------------
            mockMvc.perform(get("/v3/api-docs"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("bearerAuth")));

        } finally {
            // Clean up all test documents from MongoDB Atlas
            for (String eventId : createdEventIds) {
                List<Registration> regs = registrationRepository.findByEventIdOrderByRegistrationDateDesc(eventId);
                if (!regs.isEmpty()) {
                    registrationRepository.deleteAll(regs);
                }
                eventRepository.deleteById(eventId);
            }
            for (String userId : createdUserIds) {
                userRepository.deleteById(userId);
            }
        }
    }

    private String registerUserAndTrack(
            String name,
            String email,
            Role role,
            String organizerSecret,
            List<String> createdUserIds) throws Exception {
        RegisterRequest req = buildRegisterRequest(name, email, "Password123!", "Password123!", role);
        var builder = post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req));
        if (organizerSecret != null) {
            builder.header("X-Organizer-Secret", organizerSecret);
        }
        MvcResult result = mockMvc.perform(builder)
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        createdUserIds.add(json.get("user").get("id").asText());
        return json.get("accessToken").asText();
    }

    private String createEventAndTrack(
            String organizerToken,
            String name,
            int capacity,
            List<String> createdEventIds) throws Exception {
        CreateEventRequest req = buildCreateEventRequest(name, capacity);
        MvcResult result = mockMvc.perform(post("/api/events")
                        .header("Authorization", "Bearer " + organizerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.availableSeats").value(capacity))
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        String id = json.get("id").asText();
        createdEventIds.add(id);
        return id;
    }

    private RegisterRequest buildRegisterRequest(String name, String email, String password, String confirm, Role role) {
        RegisterRequest req = new RegisterRequest();
        req.setName(name);
        req.setEmail(email);
        req.setPassword(password);
        req.setConfirmPassword(confirm);
        req.setRole(role);
        return req;
    }

    private CreateEventRequest buildCreateEventRequest(String name, int capacity) {
        CreateEventRequest req = new CreateEventRequest();
        req.setEventName(name);
        req.setDescription("Integration test event description");
        req.setEventDate(LocalDate.now().plusDays(14));
        req.setEventTime(LocalTime.of(10, 30));
        req.setVenue("Convention Center Hall A");
        req.setMaximumCapacity(capacity);
        return req;
    }

    private UpdateEventRequest buildUpdateEventRequest(String name, int capacity, EventStatus status) {
        UpdateEventRequest req = new UpdateEventRequest();
        req.setEventName(name);
        req.setDescription("Updated integration test event description");
        req.setEventDate(LocalDate.now().plusDays(15));
        req.setEventTime(LocalTime.of(11, 0));
        req.setVenue("Convention Center Hall B");
        req.setMaximumCapacity(capacity);
        req.setStatus(status);
        return req;
    }
}
