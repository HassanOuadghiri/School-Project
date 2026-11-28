package com.sms.ui.controller;

import java.time.LocalDate;
import java.util.List;

/**
 * Raw values entered in the student form, as typed values (spinner, slider, date picker).
 *
 * @param studentId      ID text, blank → generate
 * @param name           name text
 * @param age            spinner value
 * @param grade          grade value
 * @param enrollmentDate picked date (may be {@code null} if the field is empty/invalid)
 * @param courses        selected course codes
 */
public record StudentFormData(String studentId, String name, int age, double grade,
                              LocalDate enrollmentDate, List<String> courses) {

    /**
     * Copies the course list.
     */
    public StudentFormData {
        courses = courses == null ? List.of() : List.copyOf(courses);
    }
}
