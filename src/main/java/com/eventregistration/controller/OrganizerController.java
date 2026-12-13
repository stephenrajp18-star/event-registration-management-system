package com.eventregistration.controller;

import com.eventregistration.dto.response.EventResponse;
import com.eventregistration.dto.response.OrganizerDashboardResponse;
import com.eventregistration.dto.response.RegistrationResponse;
import com.eventregistration.service.OrganizerService;
import com.eventregistration.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST endpoints for organizer dashboards, owned event listings, and attendee lookups.
 */
@RestController
@RequestMapping("/api/organizer")
@Tag(name = "Organizer", description = "Organizer dashboard metrics, owned events, and attendee management")
@SecurityRequirement(name = "bearerAuth")
public class OrganizerController {

    private final OrganizerService organizerService;

    public OrganizerController(OrganizerService organizerService) {
        this.organizerService = organizerService;
    }

    @GetMapping("/events")
    @Operation(summary = "List organizer events", description = "Returns all events created by the authenticated organizer.")
    public ResponseEntity<List<EventResponse>> getOrganizerEvents() {
        String organizerId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(organizerService.getOrganizerEvents(organizerId));
    }

    @GetMapping("/dashboard")
    @Operation(summary = "Get organizer dashboard", description = "Returns aggregate event, registration, and seat metrics for the authenticated organizer.")
    public ResponseEntity<OrganizerDashboardResponse> getDashboard() {
        String organizerId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(organizerService.getDashboard(organizerId));
    }

    @GetMapping("/events/{eventId}/registrations")
    @Operation(summary = "List registrations for an owned event", description = "Returns all registrations for a specific event owned by the authenticated organizer.")
    public ResponseEntity<List<RegistrationResponse>> getEventRegistrations(@PathVariable String eventId) {
        String organizerId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(organizerService.getEventRegistrations(eventId, organizerId));
    }
}
