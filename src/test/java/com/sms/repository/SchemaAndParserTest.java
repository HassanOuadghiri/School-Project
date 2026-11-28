package com.sms.repository;

import com.sms.domain.Course;
import com.sms.domain.Student;
import com.sms.domain.StudentSortField;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class SchemaAndParserTest {

    private PooledConnectionFactory factory;
    private TransactionManager tx;
    private SchemaMigrator migrator;
    private JdbcHelper jdbc;

    @BeforeEach
    void setUp() {
        factory = new PooledConnectionFactory(DatabaseConfig.inMemory("schema-" + UUID.randomUUID()));
        tx = new TransactionManager(factory);
        migrator = new SchemaMigrator(tx, DatabaseVendor.SQLITE);
        jdbc = new JdbcHelper(tx, 5);
    }

    @AfterEach
    void tearDown() {
        factory.close();
    }

    @Test
    void parserSplitsStatementsCommentsAndTriggers() {
        String script = """
                -- comment; with semicolon
                CREATE TABLE a (x TEXT DEFAULT 'semi;colon');
                /* block ; comment */
                CREATE TRIGGER t AFTER INSERT ON a BEGIN
                    UPDATE a SET x = 'it''s'; DELETE FROM a WHERE x = "q;";
                END;
                INSERT INTO a VALUES ('end')""";
        List<String> s = SqlScriptParser.split(script);
        assertEquals(3, s.size());
        assertTrue(s.get(0).contains("'semi;colon'"));
        assertTrue(s.get(1).startsWith("CREATE TRIGGER"));
        assertTrue(s.get(1).endsWith("END"));
        assertEquals("INSERT INTO a VALUES ('end')", s.get(2));
        assertTrue(SqlScriptParser.split("  ;; -- only comment").isEmpty());
        assertEquals(1, SqlScriptParser.split("SELECT 'unterminated").size());
        assertEquals(1, SqlScriptParser.split("SELECT 1 /* open comment").size());
    }

    @Test
    void migrationsCreateSchemaOnceAndAreIdempotent() {
        assertEquals(0, migrator.currentVersion());
        List<SchemaMigrator.Migration> available = migrator.availableMigrations();
        assertEquals(4, available.size());
        assertEquals("initial schema", available.get(0).description());
        assertEquals(4, migrator.migrate());
        assertEquals(4, migrator.currentVersion());
        assertEquals(0, migrator.migrate());

        List<String> objects = tx.withConnection("objects", c -> jdbc.query(
                "SELECT name FROM sqlite_master WHERE type IN ('table','index','trigger') ORDER BY name", rs -> rs.getString(1)));
        for (String expected : List.of("students", "courses", "enrollments", "student_history", "grade_stats",
                "idx_students_name", "idx_students_grade", "idx_enrollments_course",
                "trg_students_archive_update", "trg_stats_after_insert")) {
            assertTrue(objects.contains(expected), expected);
        }
    }

    @Test
    void migrationKeepsExistingData() {
        // simulate a V1-only database that already contains data, then upgrade it
        tx.inTransaction(c -> {
            try (Statement st = c.createStatement()) {
                st.execute("CREATE TABLE schema_version (version INTEGER PRIMARY KEY, description TEXT NOT NULL, appliedAt TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)");
                for (String sql : SqlScriptParser.split(new String(getClass().getClassLoader()
                        .getResourceAsStream("db/migration/sqlite/V1__initial_schema.sql").readAllBytes()))) {
                    st.execute(sql);
                }
                st.execute("INSERT INTO schema_version (version, description) VALUES (1, 'initial schema')");
                st.execute("INSERT INTO students VALUES ('OLD1', 'Legacy Student', 30, 70.0, '2010-01-01')");
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
            return null;
        });
        assertEquals(1, migrator.currentVersion());
        assertEquals(3, migrator.migrate());
        JdbcStudentRepository repo = new JdbcStudentRepository(jdbc, new JdbcCourseRepository(jdbc));
        Student legacy = tx.withConnection("find", c -> repo.findById("OLD1")).orElseThrow();
        assertEquals("Legacy Student", legacy.getName());
        assertEquals(1, legacy.getVersion());
        assertEquals(70.0, tx.withConnection("stats", c -> repo.readGradeStats()).averageGrade());
    }

    @Test
    void schemaConstraintsAreEnforced() {
        migrator.migrate();
        assertThrows(com.sms.exception.DataIntegrityException.class, () -> tx.inTransaction(c ->
                jdbc.update("INSERT INTO students (studentID, name, age, grade) VALUES ('X1', 'Too Young', 10, 50)")));
        assertThrows(com.sms.exception.DataIntegrityException.class, () -> tx.inTransaction(c ->
                jdbc.update("INSERT INTO students (studentID, name, age, grade) VALUES ('X2', 'Bad Grade', 20, 101)")));
        assertThrows(com.sms.exception.DataIntegrityException.class, () -> tx.inTransaction(c ->
                jdbc.update("INSERT INTO enrollments (studentID, courseCode) VALUES ('NOPE', 'NOPE')")));
    }

    @Test
    void repositoriesRoundTrip() {
        migrator.migrate();
        JdbcCourseRepository courses = new JdbcCourseRepository(jdbc);
        JdbcStudentRepository students = new JdbcStudentRepository(jdbc, courses);
        tx.inTransaction(c -> {
            courses.insert(new Course("CS101", "Intro", 6));
            assertTrue(courses.update(new Course("CS101", "Intro to CS", 6)));
            assertFalse(courses.update(new Course("XX999", "Nope", 1)));
            assertEquals(2, courses.ensureExist(List.of("MATH201", "BIO100", "MATH201", "CS101")));
            return null;
        });
        assertEquals(3L, (long) tx.withConnection("count", c -> courses.count()));
        assertEquals(Map.of("BIO100", 5, "CS101", 6, "MATH201", 5), tx.withConnection("credits", c -> courses.creditsByCourse()));
        assertEquals("Intro to CS", tx.withConnection("find", c -> courses.findById("CS101")).orElseThrow().courseName());
        assertTrue((boolean) tx.withConnection("exists", c -> courses.existsById("CS101")));

        Student a = new Student("A1B", "Alice Adams", 22, 91.5, LocalDate.of(2023, 9, 1), List.of("CS101", "NEW100"));
        a.setCourseGrade("CS101", 95.0);
        Student b = new Student("B2C", "Bob Brown", 30, 60, LocalDate.of(2021, 2, 1), List.of());
        tx.inTransaction(c -> {
            students.insertAll(List.of(a, b));
            return null;
        });
        assertEquals(1, a.getVersion());
        Student loaded = tx.withConnection("find", c -> students.findById("A1B")).orElseThrow();
        assertEquals(List.of("CS101", "NEW100"), loaded.getCourses());
        assertEquals(95.0, loaded.getCourseGrade("CS101").orElseThrow());
        assertTrue((boolean) tx.withConnection("exists", c -> courses.existsById("NEW100")), "unknown course auto-created");

        assertEquals(List.of(b, a), tx.withConnection("all", c -> students.findAll(StudentSortField.GRADE, true)));
        assertEquals(List.of(a), tx.withConnection("page", c -> students.findPage(1, 1, StudentSortField.NAME, false)));
        assertThrows(IllegalArgumentException.class, () -> tx.withConnection("page", c -> students.findPage(-1, 1, StudentSortField.NAME, true)));
        assertEquals(List.of(a), tx.withConnection("course", c -> students.findByCourse("CS101")));
        assertEquals(List.of(b), tx.withConnection("dates", c -> students.findByEnrollmentDate(LocalDate.of(2021, 1, 1), LocalDate.of(2021, 12, 31))));
        assertEquals(List.of(a), tx.withConnection("like", c -> students.searchLike("intro")));
        assertEquals(List.of(), tx.withConnection("like", c -> students.searchLike("100%")));
        assertEquals("a\\%b\\_c\\\\", JdbcStudentRepository.escapeLike("a%b_c\\"));

        b.setGrade(65);
        assertFalse((boolean) tx.inTransaction(c -> students.updateIfVersion(b, 7)));
        assertTrue((boolean) tx.inTransaction(c -> students.updateIfVersion(b, 1)));
        assertEquals(2, b.getVersion());
        assertTrue((boolean) tx.inTransaction(c -> students.update(b)));
        assertEquals(3, b.getVersion());
        assertFalse((boolean) tx.inTransaction(c -> students.update(new Student("NOPE1", "No Body", 20, 1, LocalDate.of(2020, 1, 1), List.of()))));
        assertEquals(3, tx.withConnection("v", c -> students.findVersion("B2C")).getAsInt());
        assertTrue((boolean) tx.withConnection("v", c -> students.findVersion("NOPE1")).isEmpty());

        List<HistoryEntry> history = tx.withConnection("h", c -> students.findHistory("B2C"));
        assertEquals(2, history.size());
        assertEquals(2, history.get(0).version());
        assertEquals("UPDATE", history.get(0).changeType());

        assertTrue((boolean) tx.inTransaction(c -> students.deleteById("A1B")));
        assertFalse((boolean) tx.inTransaction(c -> students.deleteById("A1B")));
        assertEquals(0, tx.withConnection("enr", c -> jdbc.queryOne("SELECT COUNT(*) FROM enrollments", rs -> rs.getInt(1))).orElseThrow(),
                "enrollments cascade-deleted");
        assertEquals("DELETE", tx.withConnection("h", c -> students.findHistory("A1B")).get(0).changeType());
        GradeStats stats = tx.withConnection("stats", c -> students.readGradeStats());
        assertEquals(1, stats.studentCount());
        assertEquals(65.0, stats.averageGrade());
        assertTrue((boolean) tx.inTransaction(c -> courses.deleteById("CS101")));
        assertEquals(1L, (long) tx.withConnection("count", c -> students.count()));
        tx.inTransaction(c -> jdbc.update("DELETE FROM grade_stats"));
        assertEquals(GradeStats.EMPTY, tx.withConnection("stats", c -> students.readGradeStats()));
    }
}
