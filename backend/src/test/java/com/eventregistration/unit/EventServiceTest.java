package com.eventregistration.unit;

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
import com.eventregistration.service.EventService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link EventService}.
 */
@ExtendWith(MockitoExtension.class)
class EventServiceTest {

    @Mock
    private EventRepository eventRepository;

    @Mock
    private RegistrationRepository registrationRepository;

    private EventService eventService;

    @BeforeEach
    void setUp() {
        eventService = new EventService(eventRepository, registrationRepository);
    }

    @Test
    void createsEventWithInitialCapacityAndOpenStatus() {
        CreateEventRequest req = new CreateEventRequest();
        req.setEventName("  Spring Summit  ");
        req.setDescription("  Annual Java and Spring conference  ");
        req.setEventDate(LocalDate.now().plusDays(15));
        req.setEventTime(LocalTime.of(9, 30));
        req.setVenue("  Grand Hall  ");
        req.setMaximumCapacity(100);

        when(eventRepository.save(any(Event.class))).thenAnswer(inv -> {
            Event saved = inv.getArgument(0);
            saved.setId("evt-1");
            return saved;
        });

        EventResponse response = eventService.createEvent(req, "org-1");

        assertEquals("evt-1", response.id());
        assertEquals("Spring Summit", response.eventName());
        assertEquals("Annual Java and Spring conference", response.description());
        assertEquals("Grand Hall", response.venue());
        assertEquals(100, response.maximumCapacity());
        assertEquals(0, response.currentRegistrations());
        assertEquals(100, response.availableSeats());
        assertEquals(EventStatus.OPEN, response.status());
        assertEquals("org-1", response.organizerId());
    }

    @Test
    void listsEventsWithAndWithoutStatusFilter() {
        Event openEvent = buildEvent("evt-1", "org-1", 50, 10, EventStatus.OPEN);
        when(eventRepository.findByStatusOrderByEventDateAscEventTimeAsc(EventStatus.OPEN))
                .thenReturn(List.of(openEvent));
        when(eventRepository.findAll(any(Sort.class)))
                .thenReturn(List.of(openEvent));

        assertEquals(1, eventService.getAllEvents(EventStatus.OPEN).size());
        assertEquals(1, eventService.getAllEvents(null).size());
    }

    @Test
    void throwsNotFoundWhenEventMissing() {
        when(eventRepository.findById("missing")).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> eventService.getEventById("missing"));
    }

    @Test
    void updatesEventAndRecalculatesAvailableSeatsAndFullStatus() {
        Event existing = buildEvent("evt-1", "org-1", 20, 15, EventStatus.OPEN);
        when(eventRepository.findById("evt-1")).thenReturn(Optional.of(existing));
        when(eventRepository.save(any(Event.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateEventRequest req = buildUpdateRequest(15, null);
        EventResponse response = eventService.updateEvent("evt-1", req, "org-1");

        assertEquals(15, response.maximumCapacity());
        assertEquals(15, response.currentRegistrations());
        assertEquals(0, response.availableSeats());
        assertEquals(EventStatus.FULL, response.status());
    }

    @Test
    void reopensFullEventWhenCapacityIncreased() {
        Event existing = buildEvent("evt-1", "org-1", 10, 10, EventStatus.FULL);
        when(eventRepository.findById("evt-1")).thenReturn(Optional.of(existing));
        when(eventRepository.save(any(Event.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateEventRequest req = buildUpdateRequest(25, null);
        EventResponse response = eventService.updateEvent("evt-1", req, "org-1");

        assertEquals(25, response.maximumCapacity());
        assertEquals(15, response.availableSeats());
        assertEquals(EventStatus.OPEN, response.status());
    }

    @Test
    void rejectsUpdateWhenCapacityBelowCurrentRegistrations() {
        Event existing = buildEvent("evt-1", "org-1", 20, 12, EventStatus.OPEN);
        when(eventRepository.findById("evt-1")).thenReturn(Optional.of(existing));

        UpdateEventRequest req = buildUpdateRequest(10, null);
        assertThrows(BadRequestException.class, () -> eventService.updateEvent("evt-1", req, "org-1"));
        verify(eventRepository, never()).save(any());
    }

    @Test
    void rejectsUpdateByNonOwnerOrganizer() {
        Event existing = buildEvent("evt-1", "org-owner", 20, 0, EventStatus.OPEN);
        when(eventRepository.findById("evt-1")).thenReturn(Optional.of(existing));

        UpdateEventRequest req = buildUpdateRequest(30, null);
        assertThrows(ForbiddenOperationException.class, () -> eventService.updateEvent("evt-1", req, "org-other"));
        verify(eventRepository, never()).save(any());
    }

    @Test
    void deletesEventWhenNoActiveRegistrationsExist() {
        Event existing = buildEvent("evt-1", "org-1", 20, 0, EventStatus.OPEN);
        when(eventRepository.findById("evt-1")).thenReturn(Optional.of(existing));
        when(registrationRepository.countByEventIdAndRegistrationStatus("evt-1", RegistrationStatus.CONFIRMED))
                .thenReturn(0L);

        eventService.deleteEvent("evt-1", "org-1");
        verify(eventRepository).delete(existing);
    }

    @Test
    void rejectsDeleteWhenActiveRegistrationsExist() {
        Event existing = buildEvent("evt-1", "org-1", 20, 3, EventStatus.OPEN);
        when(eventRepository.findById("evt-1")).thenReturn(Optional.of(existing));
        when(registrationRepository.countByEventIdAndRegistrationStatus("evt-1", RegistrationStatus.CONFIRMED))
                .thenReturn(3L);

        assertThrows(ConflictException.class, () -> eventService.deleteEvent("evt-1", "org-1"));
        verify(eventRepository, never()).delete(any());
    }

    @Test
    void rejectsDeleteByNonOwnerOrganizer() {
        Event existing = buildEvent("evt-1", "org-owner", 20, 0, EventStatus.OPEN);
        when(eventRepository.findById("evt-1")).thenReturn(Optional.of(existing));

        assertThrows(ForbiddenOperationException.class, () -> eventService.deleteEvent("evt-1", "org-other"));
        verify(eventRepository, never()).delete(any());
    }

    private Event buildEvent(String id, String organizerId, int maxCapacity, int currentReg, EventStatus status) {
        Event event = new Event();
        event.setId(id);
        event.setEventName("Tech Conference");
        event.setDescription("A flagship developer event");
        event.setEventDate(LocalDate.now().plusDays(10));
        event.setEventTime(LocalTime.of(10, 0));
        event.setVenue("Auditorium A");
        event.setMaximumCapacity(maxCapacity);
        event.setCurrentRegistrations(currentReg);
        event.setAvailableSeats(maxCapacity - currentReg);
        event.setStatus(status);
        event.setOrganizerId(organizerId);
        return event;
    }

    private UpdateEventRequest buildUpdateRequest(int maxCapacity, EventStatus status) {
        UpdateEventRequest req = new UpdateEventRequest();
        req.setEventName("Updated Tech Conference");
        req.setDescription("Updated event description");
        req.setEventDate(LocalDate.now().plusDays(12));
        req.setEventTime(LocalTime.of(11, 0));
        req.setVenue("Auditorium B");
        req.setMaximumCapacity(maxCapacity);
        req.setStatus(status);
        return req;
    }
}
