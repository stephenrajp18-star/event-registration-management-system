package com.eventregistration.model;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * MongoDB document representing a user's registration for an event.
 * Enforces uniqueness on (userId, eventId) at the database level.
 */
@Document(collection = "registrations")
@CompoundIndex(name = "idx_user_event_unique", def = "{'userId': 1, 'eventId': 1}", unique = true)
public class Registration {

    @Id
    private String id;

    @Indexed
    private String userId;

    @Indexed
    private String eventId;

    private Instant registrationDate;

    private RegistrationStatus registrationStatus;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    public Registration() {
    }

    public Registration(String userId, String eventId, Instant registrationDate, RegistrationStatus registrationStatus) {
        this.userId = userId;
        this.eventId = eventId;
        this.registrationDate = registrationDate;
        this.registrationStatus = registrationStatus;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getEventId() {
        return eventId;
    }

    public void setEventId(String eventId) {
        this.eventId = eventId;
    }

    public Instant getRegistrationDate() {
        return registrationDate;
    }

    public void setRegistrationDate(Instant registrationDate) {
        this.registrationDate = registrationDate;
    }

    public RegistrationStatus getRegistrationStatus() {
        return registrationStatus;
    }

    public void setRegistrationStatus(RegistrationStatus registrationStatus) {
        this.registrationStatus = registrationStatus;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
