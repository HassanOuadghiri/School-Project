package com.sms.ui.controller;

import com.sms.domain.Student;
import com.sms.service.StudentAnalytics;

import java.time.LocalDate;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Which students the "Calculate Average" action includes.
 *
 * @param mode   filter mode
 * @param course course code for {@link Mode#COURSE}
 * @param from   first date for {@link Mode#DATE_RANGE} (may be {@code null})
 * @param to     last date for {@link Mode#DATE_RANGE} (may be {@code null})
 */
public record AverageFilter(Mode mode, String course, LocalDate from, LocalDate to) {

    /** Filter modes. */
    public enum Mode {
        /** Every student. */
        ALL("All students"),
        /** Students of one course. */
        COURSE("By course"),
        /** Students enrolled in a date range. */
        DATE_RANGE("By enrollment date");

        /** Text shown in combo boxes. */
        private final String label;

        /**
         * Creates a mode.
         *
         * @param label text shown in combo boxes
         */
        Mode(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /**
     * Validating constructor.
     *
     * @throws IllegalArgumentException if a course filter has no course or the range is reversed
     */
    public AverageFilter {
        Objects.requireNonNull(mode, "mode");
        if (mode == Mode.COURSE && (course == null || course.isBlank())) {
            throw new IllegalArgumentException("Choose a course");
        }
        if (mode == Mode.DATE_RANGE && from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("'From' date must not be after 'To' date");
        }
    }

    /**
     * Filter including every student.
     *
     * @return the filter
     */
    public static AverageFilter all() {
        return new AverageFilter(Mode.ALL, null, null, null);
    }

    /**
     * Converts the filter to a predicate.
     *
     * @return predicate selecting the included students
     */
    public Predicate<Student> predicate() {
        return switch (mode) {
            case ALL -> s -> true;
            case COURSE -> StudentAnalytics.inCourse(course);
            case DATE_RANGE -> StudentAnalytics.enrolledBetween(from, to);
        };
    }

    /**
     * Human readable description, e.g. {@code "course CS101"}.
     *
     * @return description
     */
    public String describe() {
        return switch (mode) {
            case ALL -> "all students";
            case COURSE -> "course " + course;
            case DATE_RANGE -> "enrolled " + (from == null ? "any time" : "from " + from)
                    + (to == null ? "" : " to " + to);
        };
    }
}
