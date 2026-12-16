package com.eventregistration.dto.response;

/**
 * Aggregated metrics for an organizer's event portfolio.
 */
public record OrganizerDashboardResponse(
        long totalEvents,
        long openEvents,
        long fullEvents,
        long cancelledEvents,
        long completedEvents,
        long totalRegistrations,
        long totalAvailableSeats
) {
}
