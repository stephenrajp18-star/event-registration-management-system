package com.eventregistration.unit;

import com.eventregistration.dto.response.RegistrationResponse;
import com.eventregistration.exception.ConflictException;
import com.eventregistration.exception.DuplicateResourceException;
import com.eventregistration.exception.ForbiddenOperationException;
import com.eventregistration.exception.ResourceNotFoundException;
import com.eventregistration.model.Event;
import com.eventregistration.model.EventStatus;
import com.eventregistration.model.Registration;
import com.eventregistration.model.RegistrationStatus;
import com.eventregistration.model.Role;
import com.eventregistration.model.User;
import com.eventregistration.repository.EventRepository;
import com.eventregistration.repository.RegistrationRepository;
import com.eventregistration.repository.UserRepository;
import com.eventregistration.service.EventService;
import com.eventregistration.service.RegistrationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link RegistrationService}.
 */
@ExtendWith(MockitoExtension.class)
class RegistrationServiceTest {

    @Mock
    private MongoTemplate mongoTemplate;

    @Mock
    private EventRepository eventRepository;

    @Mock
    private RegistrationRepository registrationRepository;

    @Mock
    private UserRepository userRepository;

    private EventService eventService;
    private RegistrationService registrationService;

    @BeforeEach
    void setUp() {
        eventService = new EventService(eventRepository, registrationRepository);
        PlatformTransactionManager noopTxManager = new PlatformTransactionManager() {
            @Override
            public TransactionStatus getTransaction(TransactionDefinition definition) {
                return new SimpleTransactionStatus();
            }

            @Override
            public void commit(TransactionStatus status) {
            }

            @Override
            public void rollback(TransactionStatus status) {
            }
        };
        registrationService = new RegistrationService(
                mongoTemplate, eventRepository, registrationRepository, userRepository, eventService, noopTxManager
        );
    }

    @Test
    void registersUserSuccessfullyWhenSeatsAvailable() {
        User user = buildUser("u-1", "Alice", "alice@example.com");
        Event openEvent = buildEvent("evt-1", "org-1", 10, 4, EventStatus.OPEN);
        Event afterSeatReserve = buildEvent("evt-1", "org-1", 10, 5, EventStatus.OPEN);

        when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
        when(eventRepository.findById("evt-1")).thenReturn(Optional.of(openEvent));
        when(registrationRepository.existsByUserIdAndEventId("u-1", "evt-1")).thenReturn(false);
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(Event.class)))
                .thenReturn(afterSeatReserve);
        when(registrationRepository.save(any(Registration.class))).thenAnswer(inv -> {
            Registration reg = inv.getArgument(0);
            reg.setId("reg-1");
            return reg;
        });

        RegistrationResponse response = registrationService.registerForEvent("evt-1", "u-1");

        assertEquals("reg-1", response.id());
        assertEquals("u-1", response.userId());
        assertEquals("Alice", response.userName());
        assertEquals("alice@example.com", response.userEmail());
        assertEquals("evt-1", response.eventId());
        assertEquals("Cloud Summit", response.eventName());
        assertEquals(RegistrationStatus.CONFIRMED, response.registrationStatus());
        assertNotNull(response.registrationDate());
        verify(mongoTemplate, times(1)).findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(Event.class));
    }

    @Test
    void automaticallyTransitionsEventToFullWhenLastSeatReserved() {
        User user = buildUser("u-1", "Alice", "alice@example.com");
        Event openEvent = buildEvent("evt-1", "org-1", 5, 4, EventStatus.OPEN);
        Event afterLastSeat = buildEvent("evt-1", "org-1", 5, 5, EventStatus.OPEN);
        Event markedFull = buildEvent("evt-1", "org-1", 5, 5, EventStatus.FULL);

        when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
        when(eventRepository.findById("evt-1")).thenReturn(Optional.of(openEvent));
        when(registrationRepository.existsByUserIdAndEventId("u-1", "evt-1")).thenReturn(false);
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(Event.class)))
                .thenReturn(afterLastSeat, markedFull);
        when(registrationRepository.save(any(Registration.class))).thenAnswer(inv -> {
            Registration reg = inv.getArgument(0);
            reg.setId("reg-last");
            return reg;
        });

        RegistrationResponse response = registrationService.registerForEvent("evt-1", "u-1");

        assertEquals("reg-last", response.id());
        // Second findAndModify transitions status to FULL
        verify(mongoTemplate, times(2)).findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(Event.class));
    }

    @Test
    void rejectsRegistrationForFullCancelledCompletedOrUpcomingEvents() {
        User user = buildUser("u-1", "Alice", "alice@example.com");
        when(userRepository.findById("u-1")).thenReturn(Optional.of(user));

        for (EventStatus status : List.of(EventStatus.FULL, EventStatus.CANCELLED, EventStatus.COMPLETED, EventStatus.UPCOMING)) {
            int current = status == EventStatus.FULL ? 10 : 2;
            Event event = buildEvent("evt-" + status, "org-1", 10, current, status);
            when(eventRepository.findById(event.getId())).thenReturn(Optional.of(event));
            assertThrows(ConflictException.class, () -> registrationService.registerForEvent(event.getId(), "u-1"));
        }
    }

    @Test
    void rejectsRegistrationWhenConcurrentRequestClaimsLastSeat() {
        User user = buildUser("u-1", "Alice", "alice@example.com");
        Event openEvent = buildEvent("evt-1", "org-1", 5, 4, EventStatus.OPEN);

        when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
        when(eventRepository.findById("evt-1")).thenReturn(Optional.of(openEvent));
        when(registrationRepository.existsByUserIdAndEventId("u-1", "evt-1")).thenReturn(false);
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(Event.class)))
                .thenReturn(null);

        assertThrows(ConflictException.class, () -> registrationService.registerForEvent("evt-1", "u-1"));
    }

    @Test
    void rejectsDuplicateRegistrationViaEarlyCheckAndDatabaseUniqueIndex() {
        User user = buildUser("u-1", "Alice", "alice@example.com");
        Event openEvent = buildEvent("evt-1", "org-1", 10, 2, EventStatus.OPEN);
        Event afterSeatReserve = buildEvent("evt-1", "org-1", 10, 3, EventStatus.OPEN);

        when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
        when(eventRepository.findById("evt-1")).thenReturn(Optional.of(openEvent));

        // 1. Early check catches duplicate
        when(registrationRepository.existsByUserIdAndEventId("u-1", "evt-1")).thenReturn(true);
        assertThrows(DuplicateResourceException.class, () -> registrationService.registerForEvent("evt-1", "u-1"));

        // 2. Concurrent race caught by unique index DuplicateKeyException
        when(registrationRepository.existsByUserIdAndEventId("u-1", "evt-1")).thenReturn(false);
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(Event.class)))
                .thenReturn(afterSeatReserve);
        when(registrationRepository.save(any(Registration.class)))
                .thenThrow(new DuplicateKeyException("duplicate key"));
        assertThrows(DuplicateResourceException.class, () -> registrationService.registerForEvent("evt-1", "u-1"));
    }

    @Test
    void throwsNotFoundWhenEventDoesNotExist() {
        User user = buildUser("u-1", "Alice", "alice@example.com");
        when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
        when(eventRepository.findById("missing")).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> registrationService.registerForEvent("missing", "u-1"));
    }

    @Test
    void returnsUserRegistrationHistory() {
        User user = buildUser("u-1", "Alice", "alice@example.com");
        Event event = buildEvent("evt-1", "org-1", 10, 1, EventStatus.OPEN);
        Registration reg = new Registration("u-1", "evt-1", Instant.now(), RegistrationStatus.CONFIRMED);
        reg.setId("reg-1");

        when(userRepository.findById("u-1")).thenReturn(Optional.of(user));
        when(registrationRepository.findByUserIdOrderByRegistrationDateDesc("u-1")).thenReturn(List.of(reg));
        when(eventRepository.findAllById(Set.of("evt-1"))).thenReturn(List.of(event));

        List<RegistrationResponse> history = registrationService.getMyRegistrations("u-1");
        assertEquals(1, history.size());
        assertEquals("Cloud Summit", history.getFirst().eventName());
        assertEquals("Alice", history.getFirst().userName());
    }

    @Test
    void enforcesOrganizerOwnershipWhenListingEventRegistrations() {
        User attendee = buildUser("u-1", "Alice", "alice@example.com");
        Event event = buildEvent("evt-1", "org-owner", 10, 1, EventStatus.OPEN);
        Registration reg = new Registration("u-1", "evt-1", Instant.now(), RegistrationStatus.CONFIRMED);
        reg.setId("reg-1");

        when(eventRepository.findById("evt-1")).thenReturn(Optional.of(event));
        when(registrationRepository.findByEventIdOrderByRegistrationDateDesc("evt-1")).thenReturn(List.of(reg));
        when(userRepository.findAllById(Set.of("u-1"))).thenReturn(List.of(attendee));

        List<RegistrationResponse> attendees = registrationService.getEventRegistrations("evt-1", "org-owner");
        assertEquals(1, attendees.size());
        assertEquals("alice@example.com", attendees.getFirst().userEmail());

        assertThrows(ForbiddenOperationException.class,
                () -> registrationService.getEventRegistrations("evt-1", "org-intruder"));
    }

    private User buildUser(String id, String name, String email) {
        User user = new User(name, email, "hashed-pw", Role.USER);
        user.setId(id);
        return user;
    }

    private Event buildEvent(String id, String organizerId, int maxCapacity, int currentReg, EventStatus status) {
        Event event = new Event();
        event.setId(id);
        event.setEventName("Cloud Summit");
        event.setDescription("Cloud architecture workshop");
        event.setEventDate(LocalDate.now().plusDays(7));
        event.setEventTime(LocalTime.of(14, 0));
        event.setVenue("Main Auditorium");
        event.setMaximumCapacity(maxCapacity);
        event.setCurrentRegistrations(currentReg);
        event.setAvailableSeats(maxCapacity - currentReg);
        event.setStatus(status);
        event.setOrganizerId(organizerId);
        return event;
    }
}
