package com.sms.service;

import java.time.Instant;

/**
 * Notification sent to {@link StudentEventListener}s after a successful (committed) change.
 *
 * @param type      what happened
 * @param studentId affected student, {@code null} for bulk events
 * @param count     number of affected students (1 for single operations)
 * @param timestamp when the event was created
 */
public record StudentEvent(Type type, String studentId, int count, Instant timestamp) {

    /** Kind of change. */
    public enum Type {
        /** A student was added. */
        ADDED,
        /** A student was updated. */
        UPDATED,
        /** A student was removed. */
        REMOVED,
        /** Students were imported from CSV / added in bulk. */
        IMPORTED,
        /** The course catalogue changed. */
        COURSES_CHANGED
    }

    /**
     * Creates an event for a single student.
     *
     * @param type      event type
     * @param studentId the student
     * @return the event
     */
    public static StudentEvent of(Type type, String studentId) {
        return new StudentEvent(type, studentId, 1, Instant.now());
    }

    /**
     * Creates a bulk event.
     *
     * @param type  event type
     * @param count number of affected students
     * @return the event
     */
    public static StudentEvent bulk(Type type, int count) {
        return new StudentEvent(type, null, count, Instant.now());
    }
}
