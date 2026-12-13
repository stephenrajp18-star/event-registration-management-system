package com.eventregistration.repository;

import com.eventregistration.model.Registration;
import com.eventregistration.model.RegistrationStatus;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

/**
 * Repository for {@link Registration} documents in the {@code registrations} collection.
 */
public interface RegistrationRepository extends MongoRepository<Registration, String> {

    List<Registration> findByUserIdOrderByRegistrationDateDesc(String userId);

    List<Registration> findByEventIdOrderByRegistrationDateDesc(String eventId);

    Optional<Registration> findByUserIdAndEventId(String userId, String eventId);

    boolean existsByUserIdAndEventId(String userId, String eventId);

    long countByEventIdAndRegistrationStatus(String eventId, RegistrationStatus registrationStatus);

    long countByEventIdInAndRegistrationStatus(List<String> eventIds, RegistrationStatus registrationStatus);
}
