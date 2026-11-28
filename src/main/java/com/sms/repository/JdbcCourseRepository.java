package com.sms.repository;

import com.sms.domain.Course;

import java.sql.SQLException;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * JDBC implementation of {@link CourseRepository}. Uses only portable SQL.
 */
public class JdbcCourseRepository implements CourseRepository {

    /** Credits given to automatically created placeholder courses. */
    public static final int DEFAULT_CREDITS = 5;

    /** Maps a {@code courses} row. */
    private static final RowMapper<Course> MAPPER = rs ->
            new Course(rs.getString("courseCode"), rs.getString("courseName"), rs.getInt("credits"));

    /** JDBC helper running statements on the current connection. */
    private final JdbcHelper jdbc;

    /**
     * Creates the repository.
     *
     * @param jdbc JDBC helper
     */
    public JdbcCourseRepository(JdbcHelper jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(Course c) throws SQLException {
        jdbc.update("INSERT INTO courses (courseCode, courseName, credits) VALUES (?, ?, ?)",
                c.courseCode(), c.courseName(), c.credits());
    }

    @Override
    public boolean update(Course c) throws SQLException {
        return jdbc.update("UPDATE courses SET courseName = ?, credits = ? WHERE courseCode = ?",
                c.courseName(), c.credits(), c.courseCode()) > 0;
    }

    @Override
    public boolean deleteById(String code) throws SQLException {
        return jdbc.update("DELETE FROM courses WHERE courseCode = ?", code) > 0;
    }

    @Override
    public Optional<Course> findById(String code) throws SQLException {
        return jdbc.queryOne("SELECT courseCode, courseName, credits FROM courses WHERE courseCode = ?", MAPPER, code);
    }

    @Override
    public List<Course> findAll() throws SQLException {
        return jdbc.query("SELECT courseCode, courseName, credits FROM courses ORDER BY courseCode", MAPPER);
    }

    @Override
    public long count() throws SQLException {
        return jdbc.queryOne("SELECT COUNT(*) FROM courses", rs -> rs.getLong(1)).orElse(0L);
    }

    @Override
    public int ensureExist(Collection<String> codes) throws SQLException {
        List<String> distinct = codes.stream().distinct().toList();
        // portable "insert if missing" (no vendor specific INSERT OR IGNORE / ON CONFLICT)
        return jdbc.batch("INSERT INTO courses (courseCode, courseName, credits) "
                        + "SELECT ?, ?, ? WHERE NOT EXISTS (SELECT 1 FROM courses WHERE courseCode = ?)",
                distinct, code -> new Object[]{code, code, DEFAULT_CREDITS, code});
    }

    @Override
    public Map<String, Integer> creditsByCourse() throws SQLException {
        Map<String, Integer> map = new LinkedHashMap<>();
        for (Course c : findAll()) {
            map.put(c.courseCode(), c.credits());
        }
        return map;
    }
}
