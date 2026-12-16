package com.eventregistration.dto.response;

import com.eventregistration.model.Event;
import com.eventregistration.model.EventStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Response representation of an event including live capacity and seat availability.
 */
public record EventResponse(
        String id,
        String eventName,
        String description,
        LocalDate eventDate,
        LocalTime eventTime,
        String venue,
        int maximumCapacity,
        int currentRegistrations,
        int availableSeats,
        EventStatus status,
        String organizerId,
        Instant createdAt,
        Instant updatedAt
) {
    public static EventResponse from(Event event) {
        return new EventResponse(
                event.getId(),
                event.getEventName(),
                event.getDescription(),
                event.getEventDate(),
                event.getEventTime(),
                event.getVenue(),
                event.getMaximumCapacity(),
                event.getCurrentRegistrations(),
                event.getAvailableSeats(),
                event.getStatus(),
                event.getOrganizerId(),
                event.getCreatedAt(),
                event.getUpdatedAt()
        );
    }
}
