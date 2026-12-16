package com.eventregistration.integration;

import com.eventregistration.model.Event;
import com.eventregistration.model.EventStatus;
import com.eventregistration.model.Registration;
import com.eventregistration.model.RegistrationStatus;
import com.eventregistration.model.Role;
import com.eventregistration.model.User;
import com.eventregistration.repository.EventRepository;
import com.eventregistration.repository.RegistrationRepository;
import com.eventregistration.repository.UserRepository;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.MongoTransactionManager;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Live integration test verifying MongoDB Atlas connectivity, indexes, CRUD,
 * unique constraints, and multi-document transaction support.
 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "MONGODB_URI", matches = ".+")
class MongoAtlasConnectionIntegrationTest {

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private RegistrationRepository registrationRepository;

    @Autowired
    private MongoTransactionManager transactionManager;

    @Test
    void atlasPingIndexesCrudAndTransactionsWork() {
        // 1. Ping MongoDB Atlas
        Document ping = mongoTemplate.executeCommand(new Document("ping", 1));
        assertEquals(1.0, ((Number) ping.get("ok")).doubleValue());

        String suffix = UUID.randomUUID().toString();
        String userId = null;
        String eventId = null;
        String registrationId = null;

        try {
            // 2. Verify CRUD on users, events, registrations
            User user = new User("Atlas Verify User", "verify-" + suffix + "@example.com", "$2a$10$dummyhash", Role.USER);
            User savedUser = userRepository.save(user);
            userId = savedUser.getId();
            assertNotNull(userId);
            assertTrue(userRepository.findByEmail(savedUser.getEmail()).isPresent());

            // Verify duplicate email throws DuplicateKeyException
            User dupUser = new User("Dup", savedUser.getEmail(), "$2a$10$dummyhash", Role.USER);
            assertThrows(DuplicateKeyException.class, () -> userRepository.save(dupUser));

            Event event = new Event();
            event.setEventName("Atlas Verify Event " + suffix);
            event.setDescription("Connectivity test event");
            event.setEventDate(LocalDate.now().plusDays(7));
            event.setEventTime(LocalTime.of(10, 0));
            event.setVenue("Online");
            event.setMaximumCapacity(10);
            event.setCurrentRegistrations(0);
            event.setAvailableSeats(10);
            event.setStatus(EventStatus.OPEN);
            event.setOrganizerId(userId);
            Event savedEvent = eventRepository.save(event);
            eventId = savedEvent.getId();
            assertNotNull(eventId);

            // Update test
            savedEvent.setVenue("Updated Venue");
            Event updatedEvent = eventRepository.save(savedEvent);
            assertEquals("Updated Venue", eventRepository.findById(eventId).orElseThrow().getVenue());

            // 3. Verify Transaction support & registration persistence
            TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
            final String finalUserId = userId;
            final String finalEventId = eventId;
            Registration savedReg = txTemplate.execute(status -> {
                Registration reg = new Registration(finalUserId, finalEventId, Instant.now(), RegistrationStatus.CONFIRMED);
                return registrationRepository.save(reg);
            });
            assertNotNull(savedReg);
            registrationId = savedReg.getId();
            assertNotNull(registrationId);

            // Verify duplicate (userId, eventId) throws DuplicateKeyException
            Registration dupReg = new Registration(userId, eventId, Instant.now(), RegistrationStatus.CONFIRMED);
            assertThrows(DuplicateKeyException.class, () -> registrationRepository.save(dupReg));

            // 4. Verify indexes exist in Atlas
            List<IndexInfo> userIndexes = mongoTemplate.indexOps(User.class).getIndexInfo();
            assertTrue(userIndexes.stream().anyMatch(i -> i.isUnique() && i.getIndexFields().stream().anyMatch(f -> "email".equals(f.getKey()))));

            List<IndexInfo> regIndexes = mongoTemplate.indexOps(Registration.class).getIndexInfo();
            assertTrue(regIndexes.stream().anyMatch(i -> i.isUnique() && "idx_user_event_unique".equals(i.getName())));
        } finally {
            if (registrationId != null) {
                registrationRepository.deleteById(registrationId);
            }
            if (eventId != null) {
                eventRepository.deleteById(eventId);
            }
            if (userId != null) {
                userRepository.deleteById(userId);
            }
        }
    }
}
