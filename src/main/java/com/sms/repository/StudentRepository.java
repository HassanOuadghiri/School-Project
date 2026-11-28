package com.sms.repository;

import com.sms.domain.Student;
import com.sms.domain.StudentSortField;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.OptionalInt;

/**
 * Repository for {@link Student} rows and their enrollments.
 */
public interface StudentRepository extends CrudRepository<Student, String> {

    /**
     * Returns all students sorted in the database.
     *
     * @param sortField sort column
     * @param ascending direction
     * @return sorted students including their courses
     * @throws SQLException on errors
     */
    List<Student> findAll(StudentSortField sortField, boolean ascending) throws SQLException;

    /**
     * Returns one page of students (LIMIT/OFFSET).
     *
     * @param offset    rows to skip
     * @param limit     page size
     * @param sortField sort column
     * @param ascending direction
     * @return the page
     * @throws SQLException on errors
     */
    List<Student> findPage(int offset, int limit, StudentSortField sortField, boolean ascending) throws SQLException;

    /**
     * SQL {@code LIKE} search over name, ID, course code and course name (case-insensitive).
     *
     * @param text search text (wildcards are escaped)
     * @return matching students ordered by name
     * @throws SQLException on errors
     */
    List<Student> searchLike(String text) throws SQLException;

    /**
     * Students enrolled in a course.
     *
     * @param courseCode the course
     * @return students ordered by name
     * @throws SQLException on errors
     */
    List<Student> findByCourse(String courseCode) throws SQLException;

    /**
     * Students enrolled between two dates (inclusive).
     *
     * @param from first date
     * @param to   last date
     * @return students ordered by enrollment date
     * @throws SQLException on errors
     */
    List<Student> findByEnrollmentDate(LocalDate from, LocalDate to) throws SQLException;

    /**
     * Inserts many students (and their enrollments) with JDBC batching.
     *
     * @param students students to insert
     * @throws SQLException on errors
     */
    void insertAll(List<Student> students) throws SQLException;

    /**
     * Optimistic-locking update: only succeeds when the stored version equals {@code expectedVersion};
     * the version is incremented.
     *
     * @param student         new state
     * @param expectedVersion version the caller loaded
     * @return {@code true} if updated, {@code false} on version mismatch or missing row
     * @throws SQLException on errors
     */
    boolean updateIfVersion(Student student, int expectedVersion) throws SQLException;

    /**
     * Returns the stored version of a student.
     *
     * @param studentId the ID
     * @return the version or empty if the student does not exist
     * @throws SQLException on errors
     */
    OptionalInt findVersion(String studentId) throws SQLException;

    /**
     * Returns the archived states of a student, newest first.
     *
     * @param studentId the ID
     * @return history entries
     * @throws SQLException on errors
     */
    List<HistoryEntry> findHistory(String studentId) throws SQLException;

    /**
     * Reads the trigger-maintained statistics cache.
     *
     * @return cached statistics
     * @throws SQLException on errors
     */
    GradeStats readGradeStats() throws SQLException;
}
