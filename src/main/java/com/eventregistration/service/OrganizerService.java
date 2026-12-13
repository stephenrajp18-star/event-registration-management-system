package com.eventregistration.service;

import com.eventregistration.dto.response.EventResponse;
import com.eventregistration.dto.response.OrganizerDashboardResponse;
import com.eventregistration.dto.response.RegistrationResponse;
import com.eventregistration.model.Event;
import com.eventregistration.model.EventStatus;
import com.eventregistration.repository.EventRepository;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Provides organizer-specific views, dashboard metrics, and attendee listings.
 */
@Service
public class OrganizerService {

    private final EventRepository eventRepository;
    private final EventService eventService;
    private final RegistrationService registrationService;

    public OrganizerService(
            EventRepository eventRepository,
            EventService eventService,
            RegistrationService registrationService) {
        this.eventRepository = eventRepository;
        this.eventService = eventService;
        this.registrationService = registrationService;
    }

    public List<EventResponse> getOrganizerEvents(String organizerId) {
        return eventService.getEventsByOrganizer(organizerId);
    }

    public OrganizerDashboardResponse getDashboard(String organizerId) {
        List<Event> events = eventRepository.findByOrganizerIdOrderByEventDateAscEventTimeAsc(organizerId);

        long openEvents = 0;
        long fullEvents = 0;
        long cancelledEvents = 0;
        long completedEvents = 0;
        long totalRegistrations = 0;
        long totalAvailableSeats = 0;

        for (Event event : events) {
            EventStatus status = event.getStatus();
            if (status == EventStatus.OPEN) {
                openEvents++;
                totalAvailableSeats += Math.max(0, event.getAvailableSeats());
            } else if (status == EventStatus.UPCOMING) {
                totalAvailableSeats += Math.max(0, event.getAvailableSeats());
            } else if (status == EventStatus.FULL) {
                fullEvents++;
            } else if (status == EventStatus.CANCELLED) {
                cancelledEvents++;
            } else if (status == EventStatus.COMPLETED) {
                completedEvents++;
            }
            totalRegistrations += Math.max(0, event.getCurrentRegistrations());
        }

        return new OrganizerDashboardResponse(
                events.size(),
                openEvents,
                fullEvents,
                cancelledEvents,
                completedEvents,
                totalRegistrations,
                totalAvailableSeats
        );
    }

    public List<RegistrationResponse> getEventRegistrations(String eventId, String organizerId) {
        return registrationService.getEventRegistrations(eventId, organizerId);
    }
}
