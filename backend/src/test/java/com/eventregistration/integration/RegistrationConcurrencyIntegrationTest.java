package com.eventregistration.integration;

import com.eventregistration.exception.ConflictException;
import com.eventregistration.exception.DuplicateResourceException;
import com.eventregistration.model.Event;
import com.eventregistration.model.EventStatus;
import com.eventregistration.model.Registration;
import com.eventregistration.model.Role;
import com.eventregistration.model.User;
import com.eventregistration.repository.EventRepository;
import com.eventregistration.repository.RegistrationRepository;
import com.eventregistration.repository.UserRepository;
import com.eventregistration.service.RegistrationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Concurrency integration tests against live MongoDB Atlas verifying that
 * simultaneous registrations never overbook an event, never produce negative seats,
 * and never allow duplicate registrations by the same user.
 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "MONGODB_URI", matches = ".+")
class RegistrationConcurrencyIntegrationTest {

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private RegistrationRepository registrationRepository;

    @Test
    void fifteenConcurrentUsersForFiveSeatsNeverOverbooks() throws Exception {
        String runId = UUID.randomUUID().toString();
        List<String> createdUserIds = new ArrayList<>();
        String eventId = null;

        try {
            User organizer = userRepository.save(new User(
                    "Concurrency Organizer",
                    "conc-org-" + runId + "@example.com",
                    "$2a$10$dummyhash",
                    Role.ORGANIZER
            ));
            createdUserIds.add(organizer.getId());

            Event event = new Event();
            event.setEventName("Limited Capacity Event " + runId);
            event.setDescription("Concurrency capacity enforcement test");
            event.setEventDate(LocalDate.now().plusDays(10));
            event.setEventTime(LocalTime.of(15, 0));
            event.setVenue("Room 101");
            event.setMaximumCapacity(5);
            event.setCurrentRegistrations(0);
            event.setAvailableSeats(5);
            event.setStatus(EventStatus.OPEN);
            event.setOrganizerId(organizer.getId());
            event = eventRepository.save(event);
            eventId = event.getId();

            List<String> attendeeIds = new ArrayList<>();
            for (int i = 0; i < 15; i++) {
                User attendee = userRepository.save(new User(
                        "Attendee " + i,
                        "conc-user-" + i + "-" + runId + "@example.com",
                        "$2a$10$dummyhash",
                        Role.USER
                ));
                attendeeIds.add(attendee.getId());
                createdUserIds.add(attendee.getId());
            }

            CountDownLatch readyLatch = new CountDownLatch(15);
            CountDownLatch startLatch = new CountDownLatch(1);
            CountDownLatch doneLatch = new CountDownLatch(15);

            AtomicInteger successCount = new AtomicInteger(0);
            AtomicInteger conflictCount = new AtomicInteger(0);
            List<Throwable> unexpectedErrors = new CopyOnWriteArrayList<>();

            final String targetEventId = eventId;
            try (ExecutorService executor = Executors.newFixedThreadPool(15)) {
                for (String attendeeId : attendeeIds) {
                    executor.submit(() -> {
                        readyLatch.countDown();
                        try {
                            startLatch.await();
                            registrationService.registerForEvent(targetEventId, attendeeId);
                            successCount.incrementAndGet();
                        } catch (ConflictException ex) {
                            conflictCount.incrementAndGet();
                        } catch (Throwable ex) {
                            unexpectedErrors.add(ex);
                        } finally {
                            doneLatch.countDown();
                        }
                    });
                }

                assertTrue(readyLatch.await(15, TimeUnit.SECONDS), "Worker threads did not become ready in time");
                startLatch.countDown();
                assertTrue(doneLatch.await(60, TimeUnit.SECONDS), "Concurrent registrations did not finish in time");
            }

            assertTrue(unexpectedErrors.isEmpty(), () -> "Unexpected errors: " + unexpectedErrors);
            assertEquals(5, successCount.get(), "Exactly 5 registrations should succeed");
            assertEquals(10, conflictCount.get(), "Exactly 10 registrations should fail with ConflictException");

            Event reloaded = eventRepository.findById(eventId).orElseThrow();
            assertEquals(5, reloaded.getCurrentRegistrations());
            assertEquals(0, reloaded.getAvailableSeats());
            assertEquals(EventStatus.FULL, reloaded.getStatus());

            List<Registration> savedRegistrations = registrationRepository.findByEventIdOrderByRegistrationDateDesc(eventId);
            assertEquals(5, savedRegistrations.size());
            Set<String> distinctUserIds = savedRegistrations.stream()
                    .map(Registration::getUserId)
                    .collect(Collectors.toSet());
            assertEquals(5, distinctUserIds.size());
        } finally {
            if (eventId != null) {
                List<Registration> regs = registrationRepository.findByEventIdOrderByRegistrationDateDesc(eventId);
                if (!regs.isEmpty()) {
                    registrationRepository.deleteAll(regs);
                }
                eventRepository.deleteById(eventId);
            }
            for (String userId : createdUserIds) {
                userRepository.deleteById(userId);
            }
        }
    }

    @Test
    void sameUserConcurrentDoubleRegistrationAllowsOnlyOne() throws Exception {
        String runId = UUID.randomUUID().toString();
        List<String> createdUserIds = new ArrayList<>();
        String eventId = null;

        try {
            User organizer = userRepository.save(new User(
                    "Double Reg Organizer",
                    "dbl-org-" + runId + "@example.com",
                    "$2a$10$dummyhash",
                    Role.ORGANIZER
            ));
            createdUserIds.add(organizer.getId());

            User user = userRepository.save(new User(
                    "Double Reg User",
                    "dbl-user-" + runId + "@example.com",
                    "$2a$10$dummyhash",
                    Role.USER
            ));
            createdUserIds.add(user.getId());

            Event event = new Event();
            event.setEventName("Double Registration Guard Event " + runId);
            event.setDescription("Same-user concurrent registration guard test");
            event.setEventDate(LocalDate.now().plusDays(12));
            event.setEventTime(LocalTime.of(16, 0));
            event.setVenue("Room 202");
            event.setMaximumCapacity(10);
            event.setCurrentRegistrations(0);
            event.setAvailableSeats(10);
            event.setStatus(EventStatus.OPEN);
            event.setOrganizerId(organizer.getId());
            event = eventRepository.save(event);
            eventId = event.getId();

            int threadCount = 5;
            CountDownLatch readyLatch = new CountDownLatch(threadCount);
            CountDownLatch startLatch = new CountDownLatch(1);
            CountDownLatch doneLatch = new CountDownLatch(threadCount);

            AtomicInteger successCount = new AtomicInteger(0);
            AtomicInteger duplicateCount = new AtomicInteger(0);
            List<Throwable> unexpectedErrors = new CopyOnWriteArrayList<>();

            final String targetEventId = eventId;
            final String targetUserId = user.getId();
            try (ExecutorService executor = Executors.newFixedThreadPool(threadCount)) {
                for (int i = 0; i < threadCount; i++) {
                    executor.submit(() -> {
                        readyLatch.countDown();
                        try {
                            startLatch.await();
                            registrationService.registerForEvent(targetEventId, targetUserId);
                            successCount.incrementAndGet();
                        } catch (DuplicateResourceException ex) {
                            duplicateCount.incrementAndGet();
                        } catch (Throwable ex) {
                            unexpectedErrors.add(ex);
                        } finally {
                            doneLatch.countDown();
                        }
                    });
                }

                assertTrue(readyLatch.await(15, TimeUnit.SECONDS), "Worker threads did not become ready in time");
                startLatch.countDown();
                assertTrue(doneLatch.await(60, TimeUnit.SECONDS), "Concurrent registrations did not finish in time");
            }

            assertTrue(unexpectedErrors.isEmpty(), () -> "Unexpected errors: " + unexpectedErrors);
            assertEquals(1, successCount.get(), "Exactly 1 registration should succeed for the same user");
            assertEquals(threadCount - 1, duplicateCount.get(), "Remaining attempts should fail with DuplicateResourceException");

            Event reloaded = eventRepository.findById(eventId).orElseThrow();
            assertEquals(1, reloaded.getCurrentRegistrations());
            assertEquals(9, reloaded.getAvailableSeats());
            assertEquals(EventStatus.OPEN, reloaded.getStatus());

            List<Registration> savedRegistrations = registrationRepository.findByEventIdOrderByRegistrationDateDesc(eventId);
            assertEquals(1, savedRegistrations.size());
        } finally {
            if (eventId != null) {
                List<Registration> regs = registrationRepository.findByEventIdOrderByRegistrationDateDesc(eventId);
                if (!regs.isEmpty()) {
                    registrationRepository.deleteAll(regs);
                }
                eventRepository.deleteById(eventId);
            }
            for (String userId : createdUserIds) {
                userRepository.deleteById(userId);
            }
        }
    }
}
