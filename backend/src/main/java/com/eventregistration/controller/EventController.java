package com.eventregistration.controller;

import com.eventregistration.dto.request.CreateEventRequest;
import com.eventregistration.dto.request.UpdateEventRequest;
import com.eventregistration.dto.response.EventResponse;
import com.eventregistration.model.EventStatus;
import com.eventregistration.service.EventService;
import com.eventregistration.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST endpoints for browsing events and organizer-managed event CRUD operations.
 */
@RestController
@RequestMapping("/api/events")
@Tag(name = "Events", description = "Public event discovery and organizer event management")
public class EventController {

    private final EventService eventService;

    public EventController(EventService eventService) {
        this.eventService = eventService;
    }

    @GetMapping
    @Operation(summary = "List events", description = "Returns all events, optionally filtered by status.")
    public ResponseEntity<List<EventResponse>> getAllEvents(
            @RequestParam(required = false) EventStatus status) {
        return ResponseEntity.ok(eventService.getAllEvents(status));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get event details", description = "Returns full details and live seat availability for an event.")
    public ResponseEntity<EventResponse> getEventById(@PathVariable String id) {
        return ResponseEntity.ok(eventService.getEventById(id));
    }

    @PostMapping
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Create an event", description = "Creates a new event owned by the authenticated organizer.")
    public ResponseEntity<EventResponse> createEvent(@Valid @RequestBody CreateEventRequest request) {
        String organizerId = SecurityUtils.getCurrentUserId();
        EventResponse created = eventService.createEvent(request, organizerId);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{id}")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Update an event", description = "Updates an event owned by the authenticated organizer.")
    public ResponseEntity<EventResponse> updateEvent(
            @PathVariable String id,
            @Valid @RequestBody UpdateEventRequest request) {
        String organizerId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(eventService.updateEvent(id, request, organizerId));
    }

    @DeleteMapping("/{id}")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Delete an event", description = "Deletes an owned event if it has no active registrations.")
    public ResponseEntity<Void> deleteEvent(@PathVariable String id) {
        String organizerId = SecurityUtils.getCurrentUserId();
        eventService.deleteEvent(id, organizerId);
        return ResponseEntity.noContent().build();
    }
}
