package com.sms.service;

import com.sms.domain.Course;
import com.sms.domain.Student;
import com.sms.domain.StudentPatch;
import com.sms.domain.StudentSortField;
import com.sms.repository.HistoryEntry;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Service contract of the Student Management System.
 *
 * <p>The first eight methods are the ones required by the assignment; the rest extend the system
 * (pagination, partial updates, courses, statistics, history, backup, observers). Several
 * overloads are {@code default} methods expressed in terms of the core operations, so decorators
 * and alternative implementations only need to implement the essentials.</p>
 *
 * <p>All methods are thread-safe in {@link StudentManagerImpl}. Errors are reported with the
 * unchecked exceptions of {@code com.sms.exception}.</p>
 */
public interface StudentManager {

    // ================================================================== required operations

    /**
     * Adds a new student (and its enrollments) in one transaction.
     *
     * @param student the student
     * @throws com.sms.exception.DuplicateStudentException if the ID is already used
     * @throws com.sms.exception.DataAccessException       on database errors (transaction rolled back)
     */
    void addStudent(Student student);

    /**
     * Removes a student; enrollments are deleted by {@code ON DELETE CASCADE} and the last state is
     * archived in {@code student_history} by a trigger.
     *
     * @param studentID the ID
     * @throws com.sms.exception.StudentNotFoundException if no such student exists
     */
    void removeStudent(String studentID);

    /**
     * Replaces the stored data of a student. If {@code updatedStudent.getVersion()} is greater than 0
     * it is used for optimistic locking.
     *
     * @param studentID      the ID of the student to update
     * @param updatedStudent new data; its ID must equal {@code studentID}
     * @throws com.sms.exception.StudentNotFoundException  if the student does not exist
     * @throws com.sms.exception.StaleStudentException     if the record was modified concurrently
     * @throws com.sms.exception.InvalidStudentIdException if the IDs differ
     */
    void updateStudent(String studentID, Student updatedStudent);

    /**
     * Returns all students sorted by name.
     *
     * @return sorted list (a new, modifiable list of copies)
     */
    default ArrayList<Student> displayAllStudents() {
        return displayAllStudents(StudentSortField.NAME, true);
    }

    /**
     * Computes the average grade of all students, ignoring statistical outliers
     * (Tukey's fences, see {@link com.sms.util.Statistics#withoutOutliers(List)}).
     *
     * @return the average, {@code 0.0} if there are no students
     */
    default double calculateAverageGrade() {
        return calculateAverageGrade(s -> true);
    }

    /**
     * Searches by name, ID, course code or course name: SQL {@code LIKE} matches first, followed by
     * fuzzy (typo tolerant) name matches.
     *
     * @param query search text; blank returns all students
     * @return matching students
     */
    ArrayList<Student> searchStudents(String query);

    /**
     * Exports all students to a CSV file (overwriting it).
     *
     * @param filePath target file
     * @throws com.sms.exception.CsvException if the file cannot be written
     */
    default void exportStudentsToCSV(String filePath) {
        exportStudents(Path.of(filePath));
    }

    /**
     * Imports students from a CSV file. Every row is validated before insertion; invalid rows and
     * rows whose ID already exists are skipped and logged.
     *
     * @param filePath source file
     * @throws com.sms.exception.CsvException if the file cannot be read or has no valid header
     */
    default void importStudentsFromCSV(String filePath) {
        importStudents(Path.of(filePath), ConflictStrategy.SKIP);
    }

    // ================================================================== extended operations

    /**
     * Adds many students in a single transaction using JDBC batch inserts. Either all or none
     * are stored.
     *
     * @param students students to add
     * @throws com.sms.exception.DuplicateStudentException if any ID already exists
     */
    void addStudents(List<Student> students);

    /**
     * Finds a student.
     *
     * @param studentID the ID
     * @return the student (a copy) or empty
     */
    Optional<Student> findStudent(String studentID);

    /**
     * Returns a student or fails.
     *
     * @param studentID the ID
     * @return the student
     * @throws com.sms.exception.StudentNotFoundException if missing
     */
    default Student getStudent(String studentID) {
        return findStudent(studentID).orElseThrow(() -> new com.sms.exception.StudentNotFoundException(studentID));
    }

    /**
     * Partial update: changes only the fields set in the patch.
     *
     * @param studentID the student
     * @param patch     fields to change
     * @return the updated student
     * @throws com.sms.exception.StudentNotFoundException if missing
     */
    Student patchStudent(String studentID, StudentPatch patch);

    /**
     * Returns all students sorted by a field.
     *
     * @param sortField field
     * @param ascending direction
     * @return sorted list
     */
    ArrayList<Student> displayAllStudents(StudentSortField sortField, boolean ascending);

    /**
     * Returns all students sorted with an arbitrary comparator (e.g. a lambda).
     *
     * @param comparator ordering
     * @return sorted list
     */
    default ArrayList<Student> displayAllStudents(Comparator<? super Student> comparator) {
        ArrayList<Student> list = displayAllStudents(StudentSortField.ID, true);
        list.sort(comparator);
        return list;
    }

    /**
     * Returns one page of students.
     *
     * @param pageIndex 0-based page
     * @param pageSize  rows per page
     * @param sortField sort field
     * @param ascending direction
     * @return the page
     */
    Page<Student> getPage(int pageIndex, int pageSize, StudentSortField sortField, boolean ascending);

    /**
     * Counts students.
     *
     * @return number of students
     */
    long countStudents();

    /**
     * Average grade of the students matching a predicate, outliers excluded.
     *
     * @param filter which students to include
     * @return the average, {@code 0.0} if none match
     */
    double calculateAverageGrade(Predicate<Student> filter);

    /**
     * Average grade of the students enrolled in a course.
     *
     * @param courseCode the course
     * @return the average, {@code 0.0} if none
     */
    default double calculateAverageGrade(String courseCode) {
        return calculateAverageGrade(StudentAnalytics.inCourse(courseCode));
    }

    /**
     * Average grade of the students enrolled in a date range.
     *
     * @param from first date (inclusive, {@code null} = no lower bound)
     * @param to   last date (inclusive, {@code null} = no upper bound)
     * @return the average, {@code 0.0} if none
     */
    default double calculateAverageGrade(LocalDate from, LocalDate to) {
        return calculateAverageGrade(StudentAnalytics.enrolledBetween(from, to));
    }

    /**
     * Average grade as maintained by the database triggers in {@code grade_stats} (no outlier filter).
     *
     * @return cached average, {@code 0.0} if no students
     */
    double getCachedAverageGrade();

    /**
     * Full grade statistics for the students matching a filter.
     *
     * @param filter which students to include
     * @return statistics
     */
    GradeStatistics getStatistics(Predicate<Student> filter);

    /**
     * Credit-weighted GPA of a student (credits come from the {@code courses} table).
     *
     * @param studentID the student
     * @return GPA on a 4.0 scale
     */
    double calculateGPA(String studentID);

    /**
     * Exports all students.
     *
     * @param file target file
     * @return number of exported students
     */
    int exportStudents(Path file);

    /**
     * Imports students with a conflict strategy.
     *
     * @param file     source file
     * @param strategy what to do with existing IDs
     * @return detailed result
     */
    ImportResult importStudents(Path file, ConflictStrategy strategy);

    /**
     * Returns the course catalogue.
     *
     * @return courses ordered by code
     */
    List<Course> getAllCourses();

    /**
     * Adds or updates a course.
     *
     * @param course the course
     */
    void saveCourse(Course course);

    /**
     * Deletes a course; its enrollments are removed by cascade.
     *
     * @param courseCode the course
     * @return {@code true} if it existed
     */
    boolean removeCourse(String courseCode);

    /**
     * Change history of a student (newest first).
     *
     * @param studentID the student
     * @return archived versions
     */
    List<HistoryEntry> getHistory(String studentID);

    /**
     * Writes a consistent copy of the database to a file.
     *
     * @param target backup file (overwritten)
     */
    void backupDatabase(Path target);

    /**
     * Registers an observer.
     *
     * @param listener the listener
     */
    void addStudentListener(StudentEventListener listener);

    /**
     * Unregisters an observer.
     *
     * @param listener the listener
     */
    void removeStudentListener(StudentEventListener listener);
}
