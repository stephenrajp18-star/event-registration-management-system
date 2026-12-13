package com.eventregistration.unit;

import com.eventregistration.model.Event;
import com.eventregistration.model.Registration;
import com.eventregistration.model.User;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies MongoDB collection names and unique index annotations on domain models.
 */
class MongoDocumentMappingTest {

    @Test
    void collectionsAndIndexesAreConfigured() throws NoSuchFieldException {
        assertEquals("users", User.class.getAnnotation(Document.class).collection());
        assertEquals("events", Event.class.getAnnotation(Document.class).collection());
        assertEquals("registrations", Registration.class.getAnnotation(Document.class).collection());

        Field emailField = User.class.getDeclaredField("email");
        Indexed emailIndex = emailField.getAnnotation(Indexed.class);
        assertNotNull(emailIndex);
        assertTrue(emailIndex.unique());

        CompoundIndex regCompound = Registration.class.getAnnotation(CompoundIndex.class);
        assertNotNull(regCompound);
        assertTrue(regCompound.unique());
        assertTrue(regCompound.def().contains("userId"));
        assertTrue(regCompound.def().contains("eventId"));
    }
}
