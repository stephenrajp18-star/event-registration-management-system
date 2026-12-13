package com.eventregistration;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Baseline unit test verifying the application entry class is properly configured.
 */
class EventRegistrationApplicationTests {

    @Test
    void applicationClassLoadsCleanly() {
        EventRegistrationApplication app = new EventRegistrationApplication();
        assertNotNull(app);
    }
}
