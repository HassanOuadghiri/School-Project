package com.sms.domain;

import com.sms.exception.InvalidAgeException;
import com.sms.exception.InvalidCourseException;
import com.sms.exception.InvalidEnrollmentDateException;
import com.sms.exception.InvalidGradeException;
import com.sms.exception.InvalidNameException;
import com.sms.exception.InvalidStudentIdException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Central place for all business validation rules. Used by {@link Student} setters, by the CSV
 * importer and by the GUI's real-time input verifiers, so every entry point enforces exactly the
 * same rules.
 *
 * <p>Every {@code validateX} method either returns a normalised value or throws the matching
 * {@link com.sms.exception.ValidationException} sub-type. The {@code isValidX} variants never throw
 * and are meant for live UI feedback.</p>
 */
public final class StudentValidator {

    /** Minimum allowed age (inclusive). */
    public static final int MIN_AGE = 18;
    /** Maximum allowed age (inclusive). */
    public static final int MAX_AGE = 100;
    /** Lowest possible grade (inclusive). */
    public static final double MIN_GRADE = 0.0;
    /** Highest possible grade (inclusive). */
    public static final double MAX_GRADE = 100.0;
    /** Maximum number of decimal places allowed for a grade. */
    public static final int GRADE_SCALE = 2;
    /** Maximum length of a name. */
    public static final int MAX_NAME_LENGTH = 100;
    /** Earliest plausible enrollment date. */
    public static final LocalDate MIN_ENROLLMENT_DATE = LocalDate.of(1900, 1, 1);
    /** Minimum course credits. */
    public static final int MIN_CREDITS = 1;
    /** Maximum course credits. */
    public static final int MAX_CREDITS = 30;

    /** Letters (any alphabet) separated by single spaces or hyphens - e.g. "Anne-Marie de Vries". */
    private static final Pattern NAME_PATTERN = Pattern.compile("^\\p{L}+(?:[ -]\\p{L}+)*$");
    /** Alphanumeric ID, 3 to 36 characters. */
    private static final Pattern ID_PATTERN = Pattern.compile("^[A-Z0-9]{3,36}$");
    /** Course code such as CS101, MATH-201 or BIO220L. */
    private static final Pattern COURSE_PATTERN = Pattern.compile("^[A-Z]{2,6}-?[0-9]{2,4}[A-Z]?$");

    /** Utility class - not instantiable. */
    private StudentValidator() {
        // utility class
    }

    /**
     * Validates and normalises a name: trims it and collapses repeated whitespace.
     *
     * @param name the raw name
     * @return the normalised name
     * @throws InvalidNameException if the name is blank, too long or contains forbidden characters
     */
    public static String validateName(String name) {
        if (name == null || name.isBlank()) {
            throw new InvalidNameException("Name must not be empty");
        }
        String normalised = name.trim().replaceAll("\\s+", " ");
        if (normalised.length() < 2) {
            throw new InvalidNameException("Name must have at least 2 characters");
        }
        if (normalised.length() > MAX_NAME_LENGTH) {
            throw new InvalidNameException("Name must not exceed " + MAX_NAME_LENGTH + " characters");
        }
        if (!NAME_PATTERN.matcher(normalised).matches()) {
            throw new InvalidNameException(
                    "Name may only contain letters, single spaces and hyphens (got '" + normalised + "')");
        }
        return normalised;
    }

    /**
     * Validates an age.
     *
     * @param age the age in years
     * @return the same age
     * @throws InvalidAgeException if the age is not between {@value #MIN_AGE} and {@value #MAX_AGE}
     */
    public static int validateAge(int age) {
        if (age < MIN_AGE || age > MAX_AGE) {
            throw new InvalidAgeException("Age must be between " + MIN_AGE + " and " + MAX_AGE + " (got " + age + ")");
        }
        return age;
    }

    /**
     * Validates a grade: range 0.0 - 100.0 and at most two decimal places.
     *
     * @param grade the grade
     * @return the same grade
     * @throws InvalidGradeException if the grade is NaN, infinite, out of range or too precise
     */
    public static double validateGrade(double grade) {
        if (Double.isNaN(grade) || Double.isInfinite(grade)) {
            throw new InvalidGradeException("Grade must be a number");
        }
        if (grade < MIN_GRADE || grade > MAX_GRADE) {
            throw new InvalidGradeException("Grade must be between 0.0 and 100.0 (got " + grade + ")");
        }
        if (BigDecimal.valueOf(grade).stripTrailingZeros().scale() > GRADE_SCALE) {
            throw new InvalidGradeException("Grade may have at most two decimal places (got " + grade + ")");
        }
        return grade;
    }

    /**
     * Validates and normalises (upper-cases) a student ID.
     *
     * @param id the raw ID
     * @return the upper-cased ID
     * @throws InvalidStudentIdException if the ID is blank or not 3-36 alphanumeric characters
     */
    public static String validateStudentId(String id) {
        if (id == null || id.isBlank()) {
            throw new InvalidStudentIdException("Student ID must not be empty");
        }
        String normalised = id.trim().toUpperCase(Locale.ROOT);
        if (!ID_PATTERN.matcher(normalised).matches()) {
            throw new InvalidStudentIdException(
                    "Student ID must be 3-36 letters or digits without spaces (got '" + id.trim() + "')");
        }
        return normalised;
    }

    /**
     * Validates an enrollment date.
     *
     * @param date the date
     * @return the same date
     * @throws InvalidEnrollmentDateException if the date is missing, in the future or before 1900
     */
    public static LocalDate validateEnrollmentDate(LocalDate date) {
        if (date == null) {
            throw new InvalidEnrollmentDateException("Enrollment date is required");
        }
        if (date.isAfter(LocalDate.now())) {
            throw new InvalidEnrollmentDateException("Enrollment date cannot be in the future (got " + date + ")");
        }
        if (date.isBefore(MIN_ENROLLMENT_DATE)) {
            throw new InvalidEnrollmentDateException("Enrollment date cannot be before " + MIN_ENROLLMENT_DATE);
        }
        return date;
    }

    /**
     * Validates and normalises (upper-cases, trims) a course code.
     *
     * @param code the raw course code
     * @return the normalised code
     * @throws InvalidCourseException if the code does not look like {@code CS101} / {@code MATH-201}
     */
    public static String validateCourseCode(String code) {
        if (code == null || code.isBlank()) {
            throw new InvalidCourseException("Course code must not be empty");
        }
        String normalised = code.trim().toUpperCase(Locale.ROOT);
        if (!COURSE_PATTERN.matcher(normalised).matches()) {
            throw new InvalidCourseException(
                    "Course code must look like CS101 or MATH-201 (got '" + code.trim() + "')");
        }
        return normalised;
    }

    /**
     * Validates course credits.
     *
     * @param credits number of credits
     * @return the same value
     * @throws InvalidCourseException if outside {@value #MIN_CREDITS}-{@value #MAX_CREDITS}
     */
    public static int validateCredits(int credits) {
        if (credits < MIN_CREDITS || credits > MAX_CREDITS) {
            throw new InvalidCourseException("Credits must be between " + MIN_CREDITS + " and " + MAX_CREDITS);
        }
        return credits;
    }

    /**
     * Non-throwing name check for live UI validation.
     *
     * @param name candidate name
     * @return {@code true} if {@link #validateName(String)} would accept it
     */
    public static boolean isValidName(String name) {
        try {
            validateName(name);
            return true;
        } catch (InvalidNameException e) {
            return false;
        }
    }

    /**
     * Non-throwing ID check for live UI validation.
     *
     * @param id candidate ID
     * @return {@code true} if {@link #validateStudentId(String)} would accept it
     */
    public static boolean isValidStudentId(String id) {
        try {
            validateStudentId(id);
            return true;
        } catch (InvalidStudentIdException e) {
            return false;
        }
    }

    /**
     * Non-throwing grade check for live UI validation.
     *
     * @param grade candidate grade
     * @return {@code true} if {@link #validateGrade(double)} would accept it
     */
    public static boolean isValidGrade(double grade) {
        try {
            validateGrade(grade);
            return true;
        } catch (InvalidGradeException e) {
            return false;
        }
    }

    /**
     * Non-throwing course code check.
     *
     * @param code candidate code
     * @return {@code true} if {@link #validateCourseCode(String)} would accept it
     */
    public static boolean isValidCourseCode(String code) {
        try {
            validateCourseCode(code);
            return true;
        } catch (InvalidCourseException e) {
            return false;
        }
    }
}
