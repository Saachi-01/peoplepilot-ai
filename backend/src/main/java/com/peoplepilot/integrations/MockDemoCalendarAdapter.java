package com.peoplepilot.integrations;

import com.peoplepilot.common.exception.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * [MOCK DEMO CALENDAR ADAPTER]
 * In-memory tenant-isolated mock Google Calendar adapter for scheduling orientation
 * and exit interviews without live Google Workspace OAuth credentials.
 */
@Component
public class MockDemoCalendarAdapter {

    private static final Logger log = LoggerFactory.getLogger(MockDemoCalendarAdapter.class);
    private final Map<UUID, CalendarEvent> events = new ConcurrentHashMap<>();
    private final Map<String, UUID> idempotencyIndex = new ConcurrentHashMap<>();

    public List<String> checkAvailability(UUID orgId, String dateIso) {
        return List.of(
                dateIso + "T10:00:00Z",
                dateIso + "T14:00:00Z",
                dateIso + "T16:30:00Z"
        );
    }

    public CalendarEvent createEvent(
            UUID orgId,
            String title,
            String startTimeIso,
            int durationMinutes,
            List<String> attendees,
            String idempotencyKey
    ) {
        if (idempotencyKey != null) {
            UUID existingId = idempotencyIndex.get(orgId + ":" + idempotencyKey);
            if (existingId != null && events.containsKey(existingId)) {
                return events.get(existingId);
            }
        }
        UUID id = UUID.randomUUID();
        CalendarEvent event = new CalendarEvent(
                id,
                orgId,
                title,
                startTimeIso,
                durationMinutes,
                attendees,
                "SCHEDULED",
                "MOCK_DEMO_CALENDAR",
                Instant.now()
        );
        events.put(id, event);
        if (idempotencyKey != null) {
            idempotencyIndex.put(orgId + ":" + idempotencyKey, id);
        }
        log.info("[MOCK DEMO CALENDAR] Created event {} ({}) for org {}", id, title, orgId);
        return event;
    }

    public CalendarEvent rescheduleEvent(UUID orgId, UUID eventId, String newStartTimeIso) {
        CalendarEvent current = events.get(eventId);
        if (current == null || !current.organizationId().equals(orgId)) {
            throw new ResourceNotFoundException("Calendar event not found");
        }
        CalendarEvent updated = new CalendarEvent(
                current.id(),
                current.organizationId(),
                current.title(),
                newStartTimeIso,
                current.durationMinutes(),
                current.attendees(),
                "RESCHEDULED",
                current.providerMode(),
                Instant.now()
        );
        events.put(eventId, updated);
        return updated;
    }

    public CalendarEvent cancelEvent(UUID orgId, UUID eventId) {
        CalendarEvent current = events.get(eventId);
        if (current == null || !current.organizationId().equals(orgId)) {
            throw new ResourceNotFoundException("Calendar event not found");
        }
        CalendarEvent cancelled = new CalendarEvent(
                current.id(),
                current.organizationId(),
                current.title(),
                current.startTimeIso(),
                current.durationMinutes(),
                current.attendees(),
                "CANCELLED",
                current.providerMode(),
                Instant.now()
        );
        events.put(eventId, cancelled);
        return cancelled;
    }

    public record CalendarEvent(
            UUID id,
            UUID organizationId,
            String title,
            String startTimeIso,
            int durationMinutes,
            List<String> attendees,
            String status,
            String providerMode,
            Instant updatedAt
    ) {
    }
}
