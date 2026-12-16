package com.eventregistration.repository;

import com.eventregistration.model.Event;
import com.eventregistration.model.EventStatus;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

/**
 * Repository for {@link Event} documents in the {@code events} collection.
 */
public interface EventRepository extends MongoRepository<Event, String> {

    List<Event> findByOrganizerIdOrderByEventDateAscEventTimeAsc(String organizerId);

    List<Event> findByStatusOrderByEventDateAscEventTimeAsc(EventStatus status);

    List<Event> findByStatusInOrderByEventDateAscEventTimeAsc(List<EventStatus> statuses);

    long countByOrganizerId(String organizerId);
}
