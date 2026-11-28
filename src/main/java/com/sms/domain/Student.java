package com.sms.domain;

import com.sms.exception.InvalidCourseException;
import com.sms.exception.InvalidGradeException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Domain model of a student.
 *
 * <p>Every setter delegates to {@link StudentValidator}, so a {@code Student} instance can never
 * hold invalid data: invalid input results in a {@link com.sms.exception.ValidationException}
 * sub-type ({@link com.sms.exception.InvalidAgeException}, ...).</p>
 *
 * <p>Two students are equal when they have the same {@link #getStudentID() student ID}; this makes
 * the class safe to use in hash based collections.</p>
 *
 * <p>The class is not thread-safe; the service layer hands out copies (see {@link #copy()}) so that
 * shared instances are never mutated concurrently.</p>
 */
public class Student {

    /** Display format for dates, e.g. {@code 05 Sep 2024}. */
    public static final DateTimeFormatter DISPLAY_DATE = DateTimeFormatter.ofPattern("dd MMM yyyy");

    /** Unique, upper-case alphanumeric identifier. */
    private String studentID;
    /** Full name (letters, spaces and hyphens only). */
    private String name;
    /** Age in years, 18 - 100. */
    private int age;
    /** Overall grade average, 0.0 - 100.0 with at most two decimals. */
    private double grade;
    /** Date the student enrolled. */
    private LocalDate enrollmentDate;
    /** Codes of the courses the student is enrolled in (no duplicates, insertion ordered). */
    private ArrayList<String> courses;
    /** Optional grade the student obtained per course (key = course code). */
    private final Map<String, Double> courseGrades = new LinkedHashMap<>();
    /** Optimistic-locking version, incremented by the database on every update. 0 = not yet stored. */
    private int version;

    /**
     * Basic constructor: generates a new ID, enrolls the student today and starts with no courses.
     *
     * @param name  full name
     * @param age   age (18 - 100)
     * @param grade overall grade (0.0 - 100.0)
     * @throws com.sms.exception.ValidationException if any argument is invalid
     */
    public Student(String name, int age, double grade) {
        this(StudentIdGenerator.generate(), name, age, grade, LocalDate.now(), Collections.emptyList());
    }

    /**
     * Full constructor accepting every attribute including the course list.
     *
     * @param studentID      unique ID; if {@code null} or blank a new one is generated
     * @param name           full name
     * @param age            age (18 - 100)
     * @param grade          overall grade (0.0 - 100.0)
     * @param enrollmentDate enrollment date (not in the future)
     * @param courses        course codes (may be {@code null} or empty)
     * @throws com.sms.exception.ValidationException if any argument is invalid
     */
    public Student(String studentID, String name, int age, double grade,
                   LocalDate enrollmentDate, List<String> courses) {
        // Validate directly instead of calling overridable setters from the constructor.
        this.studentID = StudentValidator.validateStudentId(
                studentID == null || studentID.isBlank() ? StudentIdGenerator.generate() : studentID);
        this.name = StudentValidator.validateName(name);
        this.age = StudentValidator.validateAge(age);
        this.grade = StudentValidator.validateGrade(grade);
        this.enrollmentDate = StudentValidator.validateEnrollmentDate(enrollmentDate);
        this.courses = cleanCourses(courses);
    }

    /**
     * Validates, upper-cases and de-duplicates course codes.
     *
     * @param courses raw codes (may be {@code null})
     * @return cleaned list
     */
    private static ArrayList<String> cleanCourses(Collection<String> courses) {
        ArrayList<String> cleaned = new ArrayList<>();
        if (courses != null) {
            courses.stream()
                    .map(StudentValidator::validateCourseCode)
                    .distinct()
                    .forEach(cleaned::add);
        }
        return cleaned;
    }

    // ------------------------------------------------------------------ getters / setters

    /**
     * Returns the unique student ID.
     *
     * @return the ID, never {@code null}
     */
    public String getStudentID() {
        return studentID;
    }

    /**
     * Sets the student ID after validating it.
     *
     * @param studentID 3-36 alphanumeric characters; stored upper-case
     * @throws com.sms.exception.InvalidStudentIdException if the ID is invalid
     */
    public void setStudentID(String studentID) {
        this.studentID = StudentValidator.validateStudentId(studentID);
    }

    /**
     * Returns the full name.
     *
     * @return the name
     */
    public String getName() {
        return name;
    }

    /**
     * Sets the name after validating and normalising whitespace.
     *
     * @param name letters, spaces and hyphens only
     * @throws com.sms.exception.InvalidNameException if the name is invalid
     */
    public void setName(String name) {
        this.name = StudentValidator.validateName(name);
    }

    /**
     * Returns the age.
     *
     * @return age in years
     */
    public int getAge() {
        return age;
    }

    /**
     * Sets the age.
     *
     * @param age 18 - 100
     * @throws com.sms.exception.InvalidAgeException if out of range
     */
    public void setAge(int age) {
        this.age = StudentValidator.validateAge(age);
    }

    /**
     * Returns the overall grade average.
     *
     * @return grade between 0.0 and 100.0
     */
    public double getGrade() {
        return grade;
    }

    /**
     * Sets the overall grade.
     *
     * @param grade 0.0 - 100.0, at most two decimals
     * @throws InvalidGradeException if out of range or too precise
     */
    public void setGrade(double grade) {
        this.grade = StudentValidator.validateGrade(grade);
    }

    /**
     * Returns the enrollment date.
     *
     * @return the date
     */
    public LocalDate getEnrollmentDate() {
        return enrollmentDate;
    }

    /**
     * Sets the enrollment date.
     *
     * @param enrollmentDate a date between 1900-01-01 and today
     * @throws com.sms.exception.InvalidEnrollmentDateException if missing or implausible
     */
    public void setEnrollmentDate(LocalDate enrollmentDate) {
        this.enrollmentDate = StudentValidator.validateEnrollmentDate(enrollmentDate);
    }

    /**
     * Returns a copy of the course list (modifying it does not affect the student).
     *
     * @return the enrolled course codes in insertion order
     */
    public ArrayList<String> getCourses() {
        return new ArrayList<>(courses);
    }

    /**
     * Replaces the course list. Codes are validated, upper-cased and de-duplicated.
     * Course grades of courses that are no longer in the list are dropped.
     *
     * @param courses new course codes ({@code null} means none)
     * @throws InvalidCourseException if a code is invalid
     */
    public void setCourses(Collection<String> courses) {
        ArrayList<String> cleaned = cleanCourses(courses);
        this.courses = cleaned;
        courseGrades.keySet().retainAll(cleaned);
    }

    /**
     * Returns the optimistic-locking version.
     *
     * @return the version, 0 when the student has never been stored
     */
    public int getVersion() {
        return version;
    }

    /**
     * Sets the version. Normally only called by the persistence layer.
     *
     * @param version a non-negative version number
     * @throws IllegalArgumentException if negative
     */
    public void setVersion(int version) {
        if (version < 0) {
            throw new IllegalArgumentException("version must be >= 0");
        }
        this.version = version;
    }

    // ------------------------------------------------------------------ course handling

    /**
     * Enrolls the student in a course (no-op if already enrolled).
     *
     * @param courseCode code such as {@code CS101}
     * @return {@code true} if the course was added, {@code false} if it was already present
     * @throws InvalidCourseException if the code is invalid
     */
    public boolean addCourse(String courseCode) {
        String code = StudentValidator.validateCourseCode(courseCode);
        if (courses.contains(code)) {
            return false;
        }
        courses.add(code);
        return true;
    }

    /**
     * Removes a course (and its course grade).
     *
     * @param courseCode code of the course
     * @return {@code true} if the student was enrolled in that course
     */
    public boolean removeCourse(String courseCode) {
        if (courseCode == null) {
            return false;
        }
        String code = courseCode.trim().toUpperCase(java.util.Locale.ROOT);
        courseGrades.remove(code);
        return courses.remove(code);
    }

    /**
     * Tells whether the student is enrolled in a course (case-insensitive).
     *
     * @param courseCode the course code
     * @return {@code true} if enrolled
     */
    public boolean isEnrolledIn(String courseCode) {
        return courseCode != null && courses.contains(courseCode.trim().toUpperCase(java.util.Locale.ROOT));
    }

    /**
     * Records the grade obtained in one of the student's courses.
     *
     * @param courseCode an enrolled course
     * @param courseGrade the grade (0 - 100, two decimals) or {@code null} to clear it
     * @throws InvalidCourseException if the student is not enrolled in the course
     * @throws InvalidGradeException  if the grade is invalid
     */
    public void setCourseGrade(String courseCode, Double courseGrade) {
        String code = StudentValidator.validateCourseCode(courseCode);
        if (!courses.contains(code)) {
            throw new InvalidCourseException("Student is not enrolled in " + code);
        }
        if (courseGrade == null) {
            courseGrades.remove(code);
        } else {
            courseGrades.put(code, StudentValidator.validateGrade(courseGrade));
        }
    }

    /**
     * Returns the grade for a course, if one was recorded.
     *
     * @param courseCode the course code
     * @return the grade or {@link Optional#empty()}
     */
    public Optional<Double> getCourseGrade(String courseCode) {
        if (courseCode == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(courseGrades.get(courseCode.trim().toUpperCase(java.util.Locale.ROOT)));
    }

    /**
     * Returns an unmodifiable view of all recorded course grades.
     *
     * @return map course code → grade
     */
    public Map<String, Double> getCourseGrades() {
        return Collections.unmodifiableMap(courseGrades);
    }

    // ------------------------------------------------------------------ behaviour

    /**
     * Returns the letter grade of the overall average.
     *
     * @return letter such as {@code "A-"}
     */
    public String getLetterGrade() {
        return GradeScale.fromPercentage(grade).getLetter();
    }

    /**
     * Calculates the GPA on a 4.0 scale with every course weighted equally.
     *
     * <p>If course grades are recorded, the GPA is the mean of their grade points; otherwise it is
     * derived from the overall grade.</p>
     *
     * @return GPA between 0.00 and 4.00, rounded to two decimals
     */
    public double calculateGPA() {
        return calculateGPA(Collections.emptyMap());
    }

    /**
     * Calculates a credit-weighted GPA on a 4.0 scale.
     *
     * <p>Each recorded course grade is converted to grade points via {@link GradeScale} and weighted
     * by the credits found in {@code courseWeights} (a missing or non-positive weight counts as 1).
     * Without course grades the overall grade is used.</p>
     *
     * @param courseWeights map course code → credits (may be empty, must not be {@code null})
     * @return GPA between 0.00 and 4.00, rounded to two decimals
     */
    public double calculateGPA(Map<String, Integer> courseWeights) {
        Objects.requireNonNull(courseWeights, "courseWeights");
        if (courseGrades.isEmpty()) {
            return round2(GradeScale.fromPercentage(grade).getPoints());
        }
        double totalWeight = courseGrades.keySet().stream()
                .mapToDouble(code -> weightOf(code, courseWeights))
                .sum();
        double weightedPoints = courseGrades.entrySet().stream()
                .mapToDouble(e -> GradeScale.fromPercentage(e.getValue()).getPoints() * weightOf(e.getKey(), courseWeights))
                .sum();
        return round2(weightedPoints / totalWeight);
    }

    /**
     * Weight of a course (credits; missing or non-positive counts as 1).
     *
     * @param code    course code
     * @param weights credits per course
     * @return the weight
     */
    private static double weightOf(String code, Map<String, Integer> weights) {
        Integer w = weights.get(code);
        return w == null || w <= 0 ? 1.0 : w;
    }

    /**
     * Rounds to two decimals (HALF_UP).
     *
     * @param value value
     * @return rounded value
     */
    private static double round2(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    /**
     * Formats all details as a multi-line string. Built with a {@link StringBuilder}; the course list
     * is processed with a stream (sorted, annotated with course grades, comma-joined).
     *
     * @return human readable description
     */
    public String displayInfo() {
        String courseText = courses.isEmpty()
                ? "(none)"
                : courses.stream()
                        .sorted()
                        .map(c -> getCourseGrade(c).map(g -> c + " [" + formatGrade(g) + "]").orElse(c))
                        .collect(Collectors.joining(", "));

        return new StringBuilder(256)
                .append("Student ID : ").append(studentID).append(System.lineSeparator())
                .append("Name       : ").append(name).append(System.lineSeparator())
                .append("Age        : ").append(age).append(System.lineSeparator())
                .append("Grade      : ").append(formatGrade(grade))
                .append(" (").append(getLetterGrade()).append(", GPA ")
                .append(String.format(java.util.Locale.ROOT, "%.2f", calculateGPA())).append(')')
                .append(System.lineSeparator())
                .append("Enrolled   : ").append(enrollmentDate.format(DISPLAY_DATE)).append(System.lineSeparator())
                .append("Courses    : ").append(courseText)
                .toString();
    }

    /**
     * Formats a grade with two decimals.
     *
     * @param g grade
     * @return formatted grade
     */
    private static String formatGrade(double g) {
        return String.format(java.util.Locale.ROOT, "%.2f", g);
    }

    /**
     * Creates a deep copy (including course grades and version).
     *
     * @return an independent copy of this student
     */
    public Student copy() {
        Student s = new Student(studentID, name, age, grade, enrollmentDate, courses);
        s.courseGrades.putAll(courseGrades);
        s.version = version;
        return s;
    }

    /**
     * Students are equal when their IDs are equal.
     *
     * @param o other object
     * @return {@code true} if {@code o} is a student with the same ID
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Student)) {
            return false;
        }
        return studentID.equals(((Student) o).studentID);
    }

    /**
     * Hash code consistent with {@link #equals(Object)}.
     *
     * @return hash of the student ID
     */
    @Override
    public int hashCode() {
        return studentID.hashCode();
    }

    /**
     * Short single-line representation for logs.
     *
     * @return e.g. {@code Student[S1A2B3C4D5E6, Jane Doe, 21, 88.50]}
     */
    @Override
    public String toString() {
        return "Student[" + studentID + ", " + name + ", " + age + ", " + formatGrade(grade) + "]";
    }
}
