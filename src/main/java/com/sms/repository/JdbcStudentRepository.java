package com.sms.repository;

import com.sms.domain.Student;
import com.sms.domain.StudentSortField;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Collectors;

/**
 * JDBC implementation of {@link StudentRepository}.
 *
 * <p>Enrollments are loaded with one extra query per result list (not one per student) to avoid
 * the N+1 query problem. All SQL is parameterised; sort columns come from the
 * {@link StudentSortField} whitelist.</p>
 */
public class JdbcStudentRepository implements StudentRepository {

    /** Student columns selected by every query. */
    private static final String COLUMNS = "s.studentID, s.name, s.age, s.grade, s.enrollmentDate, s.version";
    /** Maximum number of parameters in one IN (...) list (SQLite's default limit is 999). */
    private static final int IN_CHUNK = 500;

    /** Maps a {@code students} row (without enrollments). */
    private static final RowMapper<Student> STUDENT_MAPPER = rs -> {
        String date = rs.getString("enrollmentDate");
        Student s = new Student(rs.getString("studentID"), rs.getString("name"), rs.getInt("age"),
                rs.getDouble("grade"), date == null ? LocalDate.now() : LocalDate.parse(date), List.of());
        s.setVersion(rs.getInt("version"));
        return s;
    };

    /** JDBC helper running statements on the current connection. */
    private final JdbcHelper jdbc;
    /** Course repository (unknown course codes are created on the fly). */
    private final CourseRepository courses;

    /**
     * Creates the repository.
     *
     * @param jdbc    JDBC helper
     * @param courses course repository (unknown course codes are created on the fly)
     */
    public JdbcStudentRepository(JdbcHelper jdbc, CourseRepository courses) {
        this.jdbc = jdbc;
        this.courses = courses;
    }

    // ------------------------------------------------------------------ writes

    @Override
    public void insert(Student s) throws SQLException {
        jdbc.update("INSERT INTO students (studentID, name, age, grade, enrollmentDate, version, updatedAt) "
                        + "VALUES (?, ?, ?, ?, ?, 1, CURRENT_TIMESTAMP)",
                s.getStudentID(), s.getName(), s.getAge(), s.getGrade(), s.getEnrollmentDate());
        replaceEnrollments(s);
        s.setVersion(1);
    }

    @Override
    public void insertAll(List<Student> students) throws SQLException {
        jdbc.batch("INSERT INTO students (studentID, name, age, grade, enrollmentDate, version, updatedAt) "
                        + "VALUES (?, ?, ?, ?, ?, 1, CURRENT_TIMESTAMP)", students,
                s -> new Object[]{s.getStudentID(), s.getName(), s.getAge(), s.getGrade(), s.getEnrollmentDate().toString()});
        courses.ensureExist(students.stream().flatMap(s -> s.getCourses().stream()).collect(Collectors.toList()));
        List<Object[]> rows = new ArrayList<>();
        for (Student s : students) {
            for (String c : s.getCourses()) {
                rows.add(new Object[]{s.getStudentID(), c, s.getCourseGrade(c).orElse(null)});
            }
            s.setVersion(1);
        }
        jdbc.batch("INSERT INTO enrollments (studentID, courseCode, enrollmentGrade) VALUES (?, ?, ?)", rows, r -> r);
    }

    @Override
    public boolean update(Student s) throws SQLException {
        int rows = jdbc.update("UPDATE students SET name = ?, age = ?, grade = ?, enrollmentDate = ?, "
                        + "version = version + 1, updatedAt = CURRENT_TIMESTAMP WHERE studentID = ?",
                s.getName(), s.getAge(), s.getGrade(), s.getEnrollmentDate(), s.getStudentID());
        if (rows > 0) {
            replaceEnrollments(s);
            s.setVersion(findVersion(s.getStudentID()).orElse(s.getVersion()));
        }
        return rows > 0;
    }

    @Override
    public boolean updateIfVersion(Student s, int expectedVersion) throws SQLException {
        int rows = jdbc.update("UPDATE students SET name = ?, age = ?, grade = ?, enrollmentDate = ?, "
                        + "version = version + 1, updatedAt = CURRENT_TIMESTAMP WHERE studentID = ? AND version = ?",
                s.getName(), s.getAge(), s.getGrade(), s.getEnrollmentDate(), s.getStudentID(), expectedVersion);
        if (rows > 0) {
            replaceEnrollments(s);
            s.setVersion(expectedVersion + 1);
        }
        return rows > 0;
    }

    /**
     * Rewrites the enrollment rows of a student (delete + batch insert).
     *
     * @param s the student whose enrollments are written
     * @throws SQLException on errors
     */
    private void replaceEnrollments(Student s) throws SQLException {
        jdbc.update("DELETE FROM enrollments WHERE studentID = ?", s.getStudentID());
        if (s.getCourses().isEmpty()) {
            return;
        }
        courses.ensureExist(s.getCourses());
        jdbc.batch("INSERT INTO enrollments (studentID, courseCode, enrollmentGrade) VALUES (?, ?, ?)",
                s.getCourses(), c -> new Object[]{s.getStudentID(), c, s.getCourseGrade(c).orElse(null)});
    }

    @Override
    public boolean deleteById(String id) throws SQLException {
        // enrollments are removed by ON DELETE CASCADE
        return jdbc.update("DELETE FROM students WHERE studentID = ?", id) > 0;
    }

    // ------------------------------------------------------------------ reads

    @Override
    public Optional<Student> findById(String id) throws SQLException {
        List<Student> list = jdbc.query("SELECT " + COLUMNS + " FROM students s WHERE s.studentID = ?", STUDENT_MAPPER, id);
        return list.isEmpty() ? Optional.empty() : Optional.of(withEnrollments(list).get(0));
    }

    @Override
    public boolean existsById(String id) throws SQLException {
        return jdbc.queryOne("SELECT 1 FROM students WHERE studentID = ?", rs -> Boolean.TRUE, id).isPresent();
    }

    @Override
    public List<Student> findAll() throws SQLException {
        return findAll(StudentSortField.NAME, true);
    }

    @Override
    public List<Student> findAll(StudentSortField sortField, boolean ascending) throws SQLException {
        return withEnrollments(jdbc.query("SELECT " + COLUMNS + " FROM students s ORDER BY "
                + orderBy(sortField, ascending), STUDENT_MAPPER));
    }

    @Override
    public List<Student> findPage(int offset, int limit, StudentSortField sortField, boolean ascending) throws SQLException {
        if (offset < 0 || limit < 1) {
            throw new IllegalArgumentException("offset must be >= 0 and limit >= 1");
        }
        return withEnrollments(jdbc.query("SELECT " + COLUMNS + " FROM students s ORDER BY "
                + orderBy(sortField, ascending) + " LIMIT ? OFFSET ?", STUDENT_MAPPER, limit, offset));
    }

    @Override
    public List<Student> searchLike(String text) throws SQLException {
        String pattern = "%" + escapeLike(text.trim().toLowerCase(java.util.Locale.ROOT)) + "%";
        String sql = "SELECT DISTINCT " + COLUMNS + " FROM students s "
                + "LEFT JOIN enrollments e ON e.studentID = s.studentID "
                + "LEFT JOIN courses c ON c.courseCode = e.courseCode "
                + "WHERE LOWER(s.name) LIKE ? ESCAPE '\\' OR LOWER(s.studentID) LIKE ? ESCAPE '\\' "
                + "OR LOWER(e.courseCode) LIKE ? ESCAPE '\\' OR LOWER(c.courseName) LIKE ? ESCAPE '\\' "
                + "ORDER BY s.name COLLATE NOCASE, s.studentID";
        return withEnrollments(jdbc.query(sql, STUDENT_MAPPER, pattern, pattern, pattern, pattern));
    }

    @Override
    public List<Student> findByCourse(String courseCode) throws SQLException {
        return withEnrollments(jdbc.query("SELECT " + COLUMNS + " FROM students s "
                        + "JOIN enrollments e ON e.studentID = s.studentID WHERE e.courseCode = ? "
                        + "ORDER BY s.name COLLATE NOCASE, s.studentID",
                STUDENT_MAPPER, courseCode));
    }

    @Override
    public List<Student> findByEnrollmentDate(LocalDate from, LocalDate to) throws SQLException {
        return withEnrollments(jdbc.query("SELECT " + COLUMNS + " FROM students s "
                        + "WHERE s.enrollmentDate BETWEEN ? AND ? ORDER BY s.enrollmentDate, s.studentID",
                STUDENT_MAPPER, from, to));
    }

    @Override
    public long count() throws SQLException {
        return jdbc.queryOne("SELECT COUNT(*) FROM students", rs -> rs.getLong(1)).orElse(0L);
    }

    @Override
    public OptionalInt findVersion(String studentId) throws SQLException {
        return jdbc.queryOne("SELECT version FROM students WHERE studentID = ?", rs -> rs.getInt(1), studentId)
                .map(OptionalInt::of).orElse(OptionalInt.empty());
    }

    @Override
    public List<HistoryEntry> findHistory(String studentId) throws SQLException {
        return jdbc.query("SELECT studentID, name, age, grade, enrollmentDate, version, changeType, changedAt "
                        + "FROM student_history WHERE studentID = ? ORDER BY historyID DESC",
                rs -> new HistoryEntry(rs.getString(1), rs.getString(2), rs.getInt(3), rs.getDouble(4),
                        rs.getString(5) == null ? null : LocalDate.parse(rs.getString(5)),
                        rs.getInt(6), rs.getString(7), rs.getString(8)),
                studentId);
    }

    @Override
    public GradeStats readGradeStats() throws SQLException {
        return jdbc.queryOne("SELECT studentCount, averageGrade, minGrade, maxGrade FROM grade_stats WHERE id = 1",
                rs -> new GradeStats(rs.getLong(1), nullableDouble(rs, 2), nullableDouble(rs, 3), nullableDouble(rs, 4)))
                .orElse(GradeStats.EMPTY);
    }

    // ------------------------------------------------------------------ helpers

    /**
     * Reads a nullable REAL column.
     *
     * @param rs     result set
     * @param column 1-based column
     * @return the value or {@code NaN} for SQL NULL
     * @throws SQLException on errors
     */
    private static double nullableDouble(ResultSet rs, int column) throws SQLException {
        double v = rs.getDouble(column);
        return rs.wasNull() ? Double.NaN : v;
    }

    /**
     * Builds a safe ORDER BY clause from the whitelist.
     *
     * @param field     sort field
     * @param ascending direction
     * @return ORDER BY expression with the ID as tie-breaker
     */
    private static String orderBy(StudentSortField field, boolean ascending) {
        String dir = ascending ? "ASC" : "DESC";
        return "s." + field.sqlColumn() + " " + dir + ", s.studentID " + dir;
    }

    /**
     * Escapes the LIKE wildcards {@code %} and {@code _} (and the escape char itself).
     *
     * @param text raw text
     * @return escaped text
     */
    static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    /**
     * Loads enrollments for all given students with as few queries as possible.
     *
     * @param students students loaded without courses
     * @return the same list, with courses and course grades filled in
     * @throws SQLException on errors
     */
    private List<Student> withEnrollments(List<Student> students) throws SQLException {
        if (students.isEmpty()) {
            return students;
        }
        Map<String, Student> byId = new LinkedHashMap<>();
        students.forEach(s -> byId.put(s.getStudentID(), s));
        List<String> ids = new ArrayList<>(byId.keySet());
        Map<String, List<Object[]>> enrollments = new HashMap<>();
        for (int i = 0; i < ids.size(); i += IN_CHUNK) {
            List<String> chunk = ids.subList(i, Math.min(ids.size(), i + IN_CHUNK));
            String placeholders = String.join(",", Collections.nCopies(chunk.size(), "?"));
            List<Object[]> rows = jdbc.query("SELECT studentID, courseCode, enrollmentGrade FROM enrollments "
                            + "WHERE studentID IN (" + placeholders + ") ORDER BY courseCode",
                    rs -> {
                        double g = rs.getDouble(3);
                        Double grade = rs.wasNull() ? null : g; // wasNull() must follow getDouble() directly
                        return new Object[]{rs.getString(1), rs.getString(2), grade};
                    }, chunk.toArray());
            rows.forEach(r -> enrollments.computeIfAbsent((String) r[0], k -> new ArrayList<>()).add(r));
        }
        enrollments.forEach((id, rows) -> {
            Student s = byId.get(id);
            int version = s.getVersion();
            s.setCourses(rows.stream().map(r -> (String) r[1]).collect(Collectors.toList()));
            rows.stream().filter(r -> r[2] != null).forEach(r -> s.setCourseGrade((String) r[1], (Double) r[2]));
            s.setVersion(version);
        });
        return students;
    }
}
