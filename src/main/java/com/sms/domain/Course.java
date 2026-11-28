package com.sms.domain;

import com.sms.exception.InvalidCourseException;

/**
 * Immutable course (row of the {@code courses} table).
 *
 * @param courseCode unique code such as {@code CS101} (normalised to upper case)
 * @param courseName descriptive name, 1 - 120 characters
 * @param credits    credit points (weight used for GPA), 1 - 30
 */
public record Course(String courseCode, String courseName, int credits) {

    /**
     * Validating compact constructor.
     *
     * @throws InvalidCourseException if any component is invalid
     */
    public Course {
        courseCode = StudentValidator.validateCourseCode(courseCode);
        if (courseName == null || courseName.isBlank()) {
            courseName = courseCode;
        }
        courseName = courseName.trim();
        if (courseName.length() > 120) {
            throw new InvalidCourseException("Course name must not exceed 120 characters");
        }
        StudentValidator.validateCredits(credits);
    }

    /**
     * Label used in lists, e.g. {@code "CS101 - Intro to Programming (5 cr)"}.
     *
     * @return display label
     */
    public String displayLabel() {
        return courseCode + " - " + courseName + " (" + credits + " cr)";
    }
}
