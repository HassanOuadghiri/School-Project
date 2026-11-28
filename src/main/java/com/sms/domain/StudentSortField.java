package com.sms.domain;

import java.util.Comparator;

/**
 * Fields a student list can be sorted by. Each constant provides an in-memory {@link Comparator}
 * (built with lambdas / method references) and the whitelisted SQL column used for
 * {@code ORDER BY}, so user input never reaches the SQL text.
 */
public enum StudentSortField {
    /** Sort by name (case-insensitive), ties broken by ID. */
    NAME("Name", "name COLLATE NOCASE", Comparator.comparing(Student::getName, String.CASE_INSENSITIVE_ORDER)),
    /** Sort by age. */
    AGE("Age", "age", Comparator.comparingInt(Student::getAge)),
    /** Sort by overall grade. */
    GRADE("Grade", "grade", Comparator.comparingDouble(Student::getGrade)),
    /** Sort by student ID. */
    ID("Student ID", "studentID", Comparator.comparing(Student::getStudentID)),
    /** Sort by enrollment date. */
    ENROLLMENT_DATE("Enrollment date", "enrollmentDate", Comparator.comparing(Student::getEnrollmentDate));

    /** Label for combo boxes. */
    private final String label;
    /** SQL expression for ORDER BY. */
    private final String sqlColumn;
    /** Comparator for in-memory sorting. */
    private final Comparator<Student> comparator;

    /**
     * Creates a sort field.
     *
     * @param label      text for combo boxes
     * @param sqlColumn  ORDER BY expression
     * @param comparator in-memory comparator
     */
    StudentSortField(String label, String sqlColumn, Comparator<Student> comparator) {
        this.label = label;
        this.sqlColumn = sqlColumn;
        this.comparator = comparator;
    }

    /**
     * Returns the ascending comparator, with the student ID as a stable tie-breaker.
     *
     * @return comparator
     */
    public Comparator<Student> comparator() {
        return comparator.thenComparing(Student::getStudentID);
    }

    /**
     * Returns a comparator in the requested direction.
     *
     * @param ascending {@code true} for ascending order
     * @return comparator
     */
    public Comparator<Student> comparator(boolean ascending) {
        return ascending ? comparator() : comparator().reversed();
    }

    /**
     * Returns the safe SQL ORDER BY expression.
     *
     * @return column expression
     */
    public String sqlColumn() {
        return sqlColumn;
    }

    /**
     * Returns the label.
     *
     * @return human readable label
     */
    @Override
    public String toString() {
        return label;
    }
}
