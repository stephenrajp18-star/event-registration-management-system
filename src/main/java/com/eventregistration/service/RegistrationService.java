package com.eventregistration.service;

import com.eventregistration.dto.response.RegistrationResponse;
import com.eventregistration.exception.ConflictException;
import com.eventregistration.exception.DuplicateResourceException;
import com.eventregistration.exception.ResourceNotFoundException;
import com.eventregistration.model.Event;
import com.eventregistration.model.EventStatus;
import com.eventregistration.model.Registration;
import com.eventregistration.model.RegistrationStatus;
import com.eventregistration.model.User;
import com.eventregistration.repository.EventRepository;
import com.eventregistration.repository.RegistrationRepository;
import com.eventregistration.repository.UserRepository;
import com.mongodb.MongoException;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Handles concurrency-safe event registrations with atomic seat reservation,
 * automatic FULL status transitions, transient MongoDB transaction write-conflict retries,
 * duplicate prevention, and registration queries.
 */
@Service
public class RegistrationService {

    private static final Logger log = LoggerFactory.getLogger(RegistrationService.class);
    private static final int MAX_TRANSIENT_RETRIES = 15;
    private static final int MONGO_WRITE_CONFLICT_CODE = 112;

    private final MongoTemplate mongoTemplate;
    private final EventRepository eventRepository;
    private final RegistrationRepository registrationRepository;
    private final UserRepository userRepository;
    private final EventService eventService;
    private final TransactionTemplate transactionTemplate;

    public RegistrationService(
            MongoTemplate mongoTemplate,
            EventRepository eventRepository,
            RegistrationRepository registrationRepository,
            UserRepository userRepository,
            EventService eventService,
            PlatformTransactionManager transactionManager) {
        this.mongoTemplate = mongoTemplate;
        this.eventRepository = eventRepository;
        this.registrationRepository = registrationRepository;
        this.userRepository = userRepository;
        this.eventService = eventService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /**
     * Registers a user for an event within a MongoDB transaction using an atomic
     * conditional update to guarantee no overbooking or negative available seats.
     * Retries boundedly on MongoDB TransientTransactionError / WriteConflict (code 112)
     * so concurrent users competing for remaining seats succeed cleanly.
     */
    public RegistrationResponse registerForEvent(String eventId, String userId) {
        for (int attempt = 1; attempt <= MAX_TRANSIENT_RETRIES; attempt++) {
            try {
                return transactionTemplate.execute(status -> executeRegistrationTransaction(eventId, userId));
            } catch (RuntimeException ex) {
                if (isTransientTransactionError(ex) && attempt < MAX_TRANSIENT_RETRIES) {
                    log.debug("Transient MongoDB write conflict on attempt {}/{} for event {} and user {}; retrying",
                            attempt, MAX_TRANSIENT_RETRIES, eventId, userId);
                    backoffBeforeRetry(attempt);
                    continue;
                }
                throw ex;
            }
        }
        throw new ConflictException("Event registration encountered high contention; please retry");
    }

    private RegistrationResponse executeRegistrationTransaction(String eventId, String userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        Event existingEvent = eventService.findEventOrThrow(eventId);
        validateEventOpenForRegistration(existingEvent);

        if (registrationRepository.existsByUserIdAndEventId(userId, eventId)) {
            throw new DuplicateResourceException("You are already registered for this event");
        }

        // Atomic conditional seat reservation: succeeds only if OPEN, availableSeats > 0, and currentRegistrations < maximumCapacity
        Query seatQuery = new Query(new Criteria().andOperator(
                Criteria.where("_id").is(eventId),
                Criteria.where("status").is(EventStatus.OPEN),
                Criteria.where("availableSeats").gt(0),
                Criteria.where("$expr").is(new Document("$lt", List.of("$currentRegistrations", "$maximumCapacity")))
        ));
        Update seatUpdate = new Update()
                .inc("currentRegistrations", 1)
                .inc("availableSeats", -1);

        Event updatedEvent = mongoTemplate.findAndModify(
                seatQuery,
                seatUpdate,
                FindAndModifyOptions.options().returnNew(true),
                Event.class
        );

        if (updatedEvent == null) {
            throw new ConflictException("Event is no longer open or has reached maximum capacity");
        }

        // Automatically transition status to FULL when the last seat is reserved
        if (updatedEvent.getAvailableSeats() <= 0
                || updatedEvent.getCurrentRegistrations() >= updatedEvent.getMaximumCapacity()) {
            Query fullQuery = new Query(new Criteria().andOperator(
                    Criteria.where("_id").is(eventId),
                    Criteria.where("status").is(EventStatus.OPEN),
                    Criteria.where("availableSeats").lte(0)
            ));
            Update fullUpdate = new Update().set("status", EventStatus.FULL);
            Event fullEvent = mongoTemplate.findAndModify(
                    fullQuery,
                    fullUpdate,
                    FindAndModifyOptions.options().returnNew(true),
                    Event.class
            );
            if (fullEvent != null) {
                updatedEvent = fullEvent;
            }
        }

        Registration registration = new Registration(
                userId,
                eventId,
                Instant.now(),
                RegistrationStatus.CONFIRMED
        );

        try {
            Registration saved = registrationRepository.save(registration);
            return RegistrationResponse.from(saved, user, updatedEvent);
        } catch (DuplicateKeyException ex) {
            // RuntimeException triggers TransactionTemplate rollback of the seat reservation
            throw new DuplicateResourceException("You are already registered for this event");
        }
    }

    public List<RegistrationResponse> getMyRegistrations(String userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        List<Registration> registrations = registrationRepository.findByUserIdOrderByRegistrationDateDesc(userId);
        if (registrations.isEmpty()) {
            return List.of();
        }

        Set<String> eventIds = registrations.stream()
                .map(Registration::getEventId)
                .collect(Collectors.toSet());
        Map<String, Event> eventsById = eventRepository.findAllById(eventIds).stream()
                .collect(Collectors.toMap(Event::getId, Function.identity()));

        return registrations.stream()
                .map(reg -> RegistrationResponse.from(reg, user, eventsById.get(reg.getEventId())))
                .toList();
    }

    public List<RegistrationResponse> getEventRegistrations(String eventId, String organizerId) {
        Event event = eventService.findEventOrThrow(eventId);
        eventService.verifyOwnership(event, organizerId);

        List<Registration> registrations = registrationRepository.findByEventIdOrderByRegistrationDateDesc(eventId);
        if (registrations.isEmpty()) {
            return List.of();
        }

        Set<String> userIds = registrations.stream()
                .map(Registration::getUserId)
                .collect(Collectors.toSet());
        Map<String, User> usersById = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        return registrations.stream()
                .map(reg -> RegistrationResponse.from(reg, usersById.get(reg.getUserId()), event))
                .toList();
    }

    private void validateEventOpenForRegistration(Event event) {
        if (event.getStatus() == EventStatus.CANCELLED) {
            throw new ConflictException("Cannot register for a cancelled event");
        }
        if (event.getStatus() == EventStatus.COMPLETED) {
            throw new ConflictException("Cannot register for a completed event");
        }
        if (event.getStatus() == EventStatus.UPCOMING) {
            throw new ConflictException("Event is not yet open for registration");
        }
        if (event.getStatus() == EventStatus.FULL
                || event.getAvailableSeats() <= 0
                || event.getCurrentRegistrations() >= event.getMaximumCapacity()) {
            throw new ConflictException("Event has reached maximum capacity");
        }
    }

    private boolean isTransientTransactionError(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof MongoException mongoEx) {
                if (mongoEx.hasErrorLabel(MongoException.TRANSIENT_TRANSACTION_ERROR_LABEL)
                        || mongoEx.hasErrorLabel(MongoException.UNKNOWN_TRANSACTION_COMMIT_RESULT_LABEL)
                        || mongoEx.getCode() == MONGO_WRITE_CONFLICT_CODE) {
                    return true;
                }
            }
            String message = current.getMessage();
            if (message != null && (message.contains("WriteConflict") || message.contains("TransientTransactionError"))) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private void backoffBeforeRetry(int attempt) {
        long sleepMs = Math.min(200L, 15L * attempt + ThreadLocalRandom.current().nextInt(25));
        try {
            Thread.sleep(sleepMs);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }
}
