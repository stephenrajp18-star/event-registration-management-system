package com.eventregistration.service;

import com.eventregistration.dto.request.CreateEventRequest;
import com.eventregistration.dto.request.UpdateEventRequest;
import com.eventregistration.dto.response.EventResponse;
import com.eventregistration.exception.BadRequestException;
import com.eventregistration.exception.ConflictException;
import com.eventregistration.exception.ForbiddenOperationException;
import com.eventregistration.exception.ResourceNotFoundException;
import com.eventregistration.model.Event;
import com.eventregistration.model.EventStatus;
import com.eventregistration.model.RegistrationStatus;
import com.eventregistration.repository.EventRepository;
import com.eventregistration.repository.RegistrationRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Manages event creation, listing, updates, ownership checks, and safe deletion rules.
 */
@Service
public class EventService {

    private final EventRepository eventRepository;
    private final RegistrationRepository registrationRepository;

    public EventService(EventRepository eventRepository, RegistrationRepository registrationRepository) {
        this.eventRepository = eventRepository;
        this.registrationRepository = registrationRepository;
    }

    public EventResponse createEvent(CreateEventRequest req, String organizerId) {
        Event entity = new Event();
        entity.setEventName(req.getEventName().trim());
        entity.setDescription(req.getDescription().trim());
        entity.setEventDate(req.getEventDate());
        entity.setEventTime(req.getEventTime());
        entity.setVenue(req.getVenue().trim());
        entity.setMaximumCapacity(req.getMaximumCapacity());
        entity.setCurrentRegistrations(0);
        entity.setAvailableSeats(req.getMaximumCapacity());
        entity.setStatus(EventStatus.OPEN);
        entity.setOrganizerId(organizerId);

        return EventResponse.from(eventRepository.save(entity));
    }

    public List<EventResponse> getAllEvents(EventStatus statusFilter) {
        List<Event> events = (statusFilter != null)
                ? eventRepository.findByStatusOrderByEventDateAscEventTimeAsc(statusFilter)
                : eventRepository.findAll(Sort.by(Sort.Order.asc("eventDate"), Sort.Order.asc("eventTime")));
        return events.stream().map(EventResponse::from).toList();
    }

    public EventResponse getEventById(String eventId) {
        return EventResponse.from(findEventOrThrow(eventId));
    }

    public List<EventResponse> getEventsByOrganizer(String organizerId) {
        return eventRepository.findByOrganizerIdOrderByEventDateAscEventTimeAsc(organizerId)
                .stream()
                .map(EventResponse::from)
                .toList();
    }

    public EventResponse updateEvent(String eventId, UpdateEventRequest req, String organizerId) {
        Event existing = findEventOrThrow(eventId);
        verifyOwnership(existing, organizerId);

        int newMax = req.getMaximumCapacity();
        int currentCount = existing.getCurrentRegistrations();
        if (newMax < currentCount) {
            throw new BadRequestException(
                    "Maximum capacity (" + newMax + ") cannot be less than current registrations (" + currentCount + ")"
            );
        }

        existing.setEventName(req.getEventName().trim());
        existing.setDescription(req.getDescription().trim());
        existing.setEventDate(req.getEventDate());
        existing.setEventTime(req.getEventTime());
        existing.setVenue(req.getVenue().trim());
        existing.setMaximumCapacity(newMax);
        existing.setAvailableSeats(newMax - currentCount);
        existing.setStatus(resolveUpdatedStatus(existing.getStatus(), req.getStatus(), existing.getAvailableSeats()));

        return EventResponse.from(eventRepository.save(existing));
    }

    public void deleteEvent(String eventId, String organizerId) {
        Event existing = findEventOrThrow(eventId);
        verifyOwnership(existing, organizerId);

        long activeCount = registrationRepository.countByEventIdAndRegistrationStatus(
                eventId, RegistrationStatus.CONFIRMED
        );
        if (activeCount > 0 || existing.getCurrentRegistrations() > 0) {
            throw new ConflictException(
                    "Cannot delete event with active registrations. Update event status to CANCELLED instead."
            );
        }
        eventRepository.delete(existing);
    }

    public Event findEventOrThrow(String eventId) {
        return eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found with id: " + eventId));
    }

    public void verifyOwnership(Event event, String organizerId) {
        if (!event.getOrganizerId().equals(organizerId)) {
            throw new ForbiddenOperationException("You do not have permission to manage this event");
        }
    }

    private EventStatus resolveUpdatedStatus(EventStatus current, EventStatus requested, int availableSeats) {
        EventStatus next = requested != null ? requested : current;
        if (next == EventStatus.CANCELLED || next == EventStatus.COMPLETED || next == EventStatus.UPCOMING) {
            return next;
        }
        return availableSeats == 0 ? EventStatus.FULL : EventStatus.OPEN;
    }
}
