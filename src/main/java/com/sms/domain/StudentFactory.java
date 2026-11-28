package com.sms.domain;

import com.sms.exception.InvalidAgeException;
import com.sms.exception.InvalidEnrollmentDateException;
import com.sms.exception.InvalidGradeException;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * <b>Factory pattern</b>: the single place where {@link Student} objects are created from raw
 * input (GUI text fields, CSV cells, database rows). It hides ID generation and string parsing
 * from callers and turns parse errors into the matching validation exception.
 */
public final class StudentFactory {

    /** Separator used for course lists inside a single text field or CSV cell. */
    public static final String COURSE_SEPARATOR = ";";

    /** Accepted textual date formats (ISO first). */
    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("dd/MM/yyyy"),
            DateTimeFormatter.ofPattern("dd.MM.yyyy"));

    /** Default factory using {@link StudentIdGenerator}. */
    private static final StudentFactory DEFAULT = new StudentFactory(StudentIdGenerator.INSTANCE);

    /** Strategy that produces new IDs. */
    private final Supplier<String> idGenerator;

    /**
     * Creates a factory with a custom ID strategy.
     *
     * @param idGenerator supplier of unique IDs
     */
    public StudentFactory(Supplier<String> idGenerator) {
        this.idGenerator = Objects.requireNonNull(idGenerator, "idGenerator");
    }

    /**
     * Returns the default factory.
     *
     * @return shared factory instance
     */
    public static StudentFactory getDefault() {
        return DEFAULT;
    }

    /**
     * Creates a student with a generated ID, today's enrollment date and no courses.
     *
     * @param name  full name
     * @param age   age
     * @param grade overall grade
     * @return new student
     */
    public Student create(String name, int age, double grade) {
        return new Student(idGenerator.get(), name, age, grade, LocalDate.now(), List.of());
    }

    /**
     * Creates a student from typed values; a {@code null}/blank ID gets generated.
     *
     * @param id             ID or {@code null}
     * @param name           full name
     * @param age            age
     * @param grade          grade
     * @param enrollmentDate enrollment date
     * @param courses        course codes
     * @return new student
     */
    public Student create(String id, String name, int age, double grade,
                          LocalDate enrollmentDate, Collection<String> courses) {
        String effectiveId = id == null || id.isBlank() ? idGenerator.get() : id;
        return new Student(effectiveId, name, age, grade, enrollmentDate,
                courses == null ? List.of() : List.copyOf(courses));
    }

    /**
     * Creates a student from text values (CSV cells, form fields). All parsing errors are reported
     * as the matching {@link com.sms.exception.ValidationException}.
     *
     * @param id      ID text (blank → generated)
     * @param name    name text
     * @param age     age text, e.g. {@code "21"}
     * @param grade   grade text, e.g. {@code "88.5"} (a comma decimal separator is accepted)
     * @param date    date text in ISO ({@code 2024-09-01}), {@code dd/MM/yyyy} or {@code dd.MM.yyyy};
     *                blank → today
     * @param courses course codes separated by {@code ;} (blank → none)
     * @return new student
     */
    public Student fromStrings(String id, String name, String age, String grade, String date, String courses) {
        return create(id, name, parseAge(age), parseGrade(grade), parseDate(date), parseCourses(courses));
    }

    /**
     * Parses an age.
     *
     * @param text the text
     * @return the age
     * @throws InvalidAgeException if not an integer
     */
    public static int parseAge(String text) {
        try {
            return Integer.parseInt(text == null ? "" : text.trim());
        } catch (NumberFormatException e) {
            throw new InvalidAgeException("Age must be a whole number (got '" + text + "')");
        }
    }

    /**
     * Parses a grade, accepting {@code .} or {@code ,} as decimal separator.
     *
     * @param text the text
     * @return the grade
     * @throws InvalidGradeException if not a number
     */
    public static double parseGrade(String text) {
        try {
            return Double.parseDouble(text == null ? "" : text.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new InvalidGradeException("Grade must be a number (got '" + text + "')");
        }
    }

    /**
     * Parses a date in one of the supported formats; blank means today.
     *
     * @param text the text
     * @return the date
     * @throws InvalidEnrollmentDateException if no format matches
     */
    public static LocalDate parseDate(String text) {
        if (text == null || text.isBlank()) {
            return LocalDate.now();
        }
        for (DateTimeFormatter f : DATE_FORMATS) {
            try {
                return LocalDate.parse(text.trim(), f);
            } catch (DateTimeParseException ignored) {
                // try next format
            }
        }
        throw new InvalidEnrollmentDateException("Unrecognised date '" + text + "' (use yyyy-MM-dd)");
    }

    /**
     * Splits a {@code ;}-separated course list (a {@code ,} or {@code |} also works).
     *
     * @param text the text
     * @return list of trimmed, non-empty codes
     */
    public static List<String> parseCourses(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        return Arrays.stream(text.split("[;,|]"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
    }
}
