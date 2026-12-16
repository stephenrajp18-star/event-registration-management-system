package com.eventregistration.dto.response;

import com.eventregistration.model.Event;
import com.eventregistration.model.Registration;
import com.eventregistration.model.RegistrationStatus;
import com.eventregistration.model.User;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Response representation of a user's registration for an event.
 */
public record RegistrationResponse(
        String id,
        String userId,
        String userName,
        String userEmail,
        String eventId,
        String eventName,
        LocalDate eventDate,
        LocalTime eventTime,
        String venue,
        Instant registrationDate,
        RegistrationStatus registrationStatus
) {
    public static RegistrationResponse from(Registration registration, User user, Event event) {
        return new RegistrationResponse(
                registration.getId(),
                registration.getUserId(),
                user != null ? user.getName() : null,
                user != null ? user.getEmail() : null,
                registration.getEventId(),
                event != null ? event.getEventName() : null,
                event != null ? event.getEventDate() : null,
                event != null ? event.getEventTime() : null,
                event != null ? event.getVenue() : null,
                registration.getRegistrationDate(),
                registration.getRegistrationStatus()
        );
    }
}
