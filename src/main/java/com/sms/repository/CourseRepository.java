package com.sms.repository;

import com.sms.domain.Course;

import java.sql.SQLException;
import java.util.Collection;
import java.util.Map;

/**
 * Repository for {@link Course} rows.
 */
public interface CourseRepository extends CrudRepository<Course, String> {

    /**
     * Inserts placeholder courses for codes that do not exist yet (used when a student is enrolled in
     * an unknown course, e.g. during CSV import).
     *
     * @param codes course codes
     * @return number of courses created
     * @throws SQLException on errors
     */
    int ensureExist(Collection<String> codes) throws SQLException;

    /**
     * Returns the credits of every course.
     *
     * @return map course code → credits
     * @throws SQLException on errors
     */
    Map<String, Integer> creditsByCourse() throws SQLException;
}
