package com.eventregistration.controller;

import com.eventregistration.dto.response.RegistrationResponse;
import com.eventregistration.service.RegistrationService;
import com.eventregistration.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST endpoints for user event registration, registration history, and organizer attendee lookup.
 */
@RestController
@RequestMapping("/api/registrations")
@Tag(name = "Registrations", description = "Event registration, user registration history, and event attendee listing")
@SecurityRequirement(name = "bearerAuth")
public class RegistrationController {

    private final RegistrationService registrationService;

    public RegistrationController(RegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    @PostMapping("/{eventId}")
    @Operation(summary = "Register for an event", description = "Atomically reserves a seat for the authenticated user.")
    public ResponseEntity<RegistrationResponse> registerForEvent(@PathVariable String eventId) {
        String userId = SecurityUtils.getCurrentUserId();
        RegistrationResponse response = registrationService.registerForEvent(eventId, userId);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/my")
    @Operation(summary = "List my registrations", description = "Returns all event registrations for the authenticated user.")
    public ResponseEntity<List<RegistrationResponse>> getMyRegistrations() {
        String userId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(registrationService.getMyRegistrations(userId));
    }

    @GetMapping("/event/{eventId}")
    @Operation(summary = "List event registrations", description = "Returns registered attendees for an event owned by the authenticated organizer.")
    public ResponseEntity<List<RegistrationResponse>> getEventRegistrations(@PathVariable String eventId) {
        String organizerId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(registrationService.getEventRegistrations(eventId, organizerId));
    }
}
