package com.sms.service;

import com.sms.domain.Course;
import com.sms.domain.Student;
import com.sms.domain.StudentPatch;
import com.sms.domain.StudentSortField;
import com.sms.exception.DatabaseConnectionException;
import com.sms.exception.DuplicateStudentException;
import com.sms.exception.InvalidStudentIdException;
import com.sms.exception.StaleStudentException;
import com.sms.exception.StudentNotFoundException;
import com.sms.repository.DatabaseConfig;
import com.sms.repository.HistoryEntry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static com.sms.service.TestSupport.student;
import static org.junit.jupiter.api.Assertions.*;

class StudentManagerImplTest {

    private StudentManagerImpl manager;
    private final List<StudentEvent> events = Collections.synchronizedList(new ArrayList<>());

    @BeforeEach
    void setUp() {
        manager = TestSupport.freshManager();
        manager.addStudentListener(events::add);
    }

    @AfterEach
    void tearDown() {
        StudentManagerImpl.shutdownInstance();
    }

    private void addSamples() {
        TestSupport.sampleStudents().forEach(manager::addStudent);
        events.clear();
    }

    // ------------------------------------------------------------------ singleton

    @Test
    void singletonLifecycle() {
        assertTrue(StudentManagerImpl.isInitialized());
        assertSame(manager, StudentManagerImpl.getInstance());
        assertThrows(IllegalStateException.class, () -> StudentManagerImpl.initialize(DatabaseConfig.inMemory("other")));
        assertEquals(4, manager.getSchemaVersion());
        assertTrue(manager.getDatabaseConfig().isInMemory());
        StudentManagerImpl.shutdownInstance();
        assertFalse(StudentManagerImpl.isInitialized());
        assertThrows(DatabaseConnectionException.class, manager::countStudents);
        manager.shutdown(); // idempotent
        StudentManagerImpl.shutdownInstance(); // no-op
    }

    @Test
    void getInstanceCreatesDefaultFileDatabase(@TempDir Path dir) {
        StudentManagerImpl.shutdownInstance();
        String previous = System.getProperty(StudentManagerImpl.DB_PATH_PROPERTY);
        System.setProperty(StudentManagerImpl.DB_PATH_PROPERTY, dir.resolve("sub/app.db").toString());
        try {
            StudentManagerImpl a = StudentManagerImpl.getInstance();
            assertSame(a, StudentManagerImpl.getInstance());
            a.addStudent(student("F01", "File Person", 40, 50, LocalDate.of(2020, 1, 1)));
            assertTrue(Files.exists(dir.resolve("sub/app.db")));
        } finally {
            StudentManagerImpl.shutdownInstance();
            if (previous == null) {
                System.clearProperty(StudentManagerImpl.DB_PATH_PROPERTY);
            } else {
                System.setProperty(StudentManagerImpl.DB_PATH_PROPERTY, previous);
            }
        }
    }

    @Test
    void concurrentGetInstanceReturnsOneObject() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        List<Future<StudentManagerImpl>> futures = new ArrayList<>();
        for (int i = 0; i < 32; i++) {
            futures.add(pool.submit(StudentManagerImpl::getInstance));
        }
        for (Future<StudentManagerImpl> f : futures) {
            assertSame(manager, f.get());
        }
        pool.shutdown();
    }

    // ------------------------------------------------------------------ CRUD

    @Test
    void addAndFindStudentWithCourses() {
        Student s = student("A100", "Jane Doe", 21, 88.5, LocalDate.of(2023, 9, 1), "CS101", "MATH201");
        s.setCourseGrade("CS101", 90.0);
        manager.addStudent(s);
        assertEquals(1, s.getVersion());
        Student loaded = manager.getStudent("a100");
        assertEquals("Jane Doe", loaded.getName());
        assertEquals(List.of("CS101", "MATH201"), loaded.getCourses());
        assertEquals(90.0, loaded.getCourseGrade("CS101").orElseThrow());
        assertEquals(1, manager.countStudents());
        assertEquals(StudentEvent.Type.ADDED, events.get(0).type());
        assertEquals("A100", events.get(0).studentId());
        assertTrue(manager.findStudent("NOPE1").isEmpty());
        assertTrue(manager.findStudent("bad id!").isEmpty());
        assertThrows(StudentNotFoundException.class, () -> manager.getStudent("NOPE1"));
    }

    @Test
    void duplicateIdIsRejected() {
        manager.addStudent(student("D1D", "First One", 20, 50, LocalDate.of(2020, 1, 1)));
        DuplicateStudentException e = assertThrows(DuplicateStudentException.class,
                () -> manager.addStudent(student("d1d", "Second One", 30, 60, LocalDate.of(2020, 1, 1))));
        assertEquals("D1D", e.getStudentId());
        assertEquals("First One", manager.getStudent("D1D").getName());
        assertThrows(NullPointerException.class, () -> manager.addStudent(null));
    }

    @Test
    void batchAddIsAtomic() {
        manager.addStudents(TestSupport.sampleStudents());
        assertEquals(5, manager.countStudents());
        assertEquals(StudentEvent.Type.IMPORTED, events.get(0).type());
        assertEquals(5, events.get(0).count());
        // one duplicate in the batch -> nothing inserted
        List<Student> batch = List.of(student("NEW1", "New Person", 20, 50, LocalDate.of(2020, 1, 1)),
                student("S001", "Clash Person", 20, 50, LocalDate.of(2020, 1, 1)));
        assertThrows(DuplicateStudentException.class, () -> manager.addStudents(batch));
        assertEquals(5, manager.countStudents());
        assertThrows(DuplicateStudentException.class, () -> manager.addStudents(List.of(
                student("X01", "A Person", 20, 50, LocalDate.of(2020, 1, 1)),
                student("X01", "B Person", 20, 50, LocalDate.of(2020, 1, 1)))));
        manager.addStudents(List.of()); // no-op
        assertEquals(5, manager.countStudents());
    }

    @Test
    void removeStudentCascadesAndArchives() {
        addSamples();
        manager.removeStudent("S001");
        assertTrue(manager.findStudent("S001").isEmpty());
        assertEquals(StudentEvent.Type.REMOVED, events.get(0).type());
        assertThrows(StudentNotFoundException.class, () -> manager.removeStudent("S001"));
        List<HistoryEntry> history = manager.getHistory("S001");
        assertEquals("DELETE", history.get(0).changeType());
        assertEquals(1, manager.displayAllStudents().stream().filter(s -> s.isEnrolledIn("CS101")).count());
    }

    @Test
    void updateWithVersioning() {
        addSamples();
        Student s = manager.getStudent("S002");
        assertEquals(1, s.getVersion());
        s.setGrade(81.0);
        s.addCourse("BIO100");
        manager.updateStudent("S002", s);
        assertEquals(2, s.getVersion());
        Student reloaded = manager.getStudent("S002");
        assertEquals(81.0, reloaded.getGrade());
        assertTrue(reloaded.isEnrolledIn("BIO100"));
        assertEquals(StudentEvent.Type.UPDATED, events.get(0).type());

        // a second client still holding version 1 is rejected
        Student stale = reloaded.copy();
        stale.setVersion(1);
        stale.setGrade(10);
        StaleStudentException e = assertThrows(StaleStudentException.class, () -> manager.updateStudent("S002", stale));
        assertTrue(e.isRetryable());
        assertEquals(81.0, manager.getStudent("S002").getGrade());

        // version 0 = unconditional update
        Student blind = student("S002", "Bob Smith", 23, 70, LocalDate.of(2022, 9, 1));
        manager.updateStudent("S002", blind);
        assertEquals(3, blind.getVersion());

        List<HistoryEntry> history = manager.getHistory("S002");
        assertEquals(2, history.size());
        assertEquals(81.0, history.get(0).grade());
        assertEquals(78.0, history.get(1).grade());
    }

    @Test
    void updateErrors() {
        addSamples();
        Student other = student("S999", "Not There", 20, 50, LocalDate.of(2020, 1, 1));
        assertThrows(StudentNotFoundException.class, () -> manager.updateStudent("S999", other));
        assertThrows(InvalidStudentIdException.class, () -> manager.updateStudent("S001", other));
        assertThrows(NullPointerException.class, () -> manager.updateStudent("S001", null));
    }

    @Test
    void partialUpdate() {
        addSamples();
        Student patched = manager.patchStudent("S003", StudentPatch.builder().grade(90).addCourse("CS101").build());
        assertEquals(90, patched.getGrade());
        assertEquals("Charlie Brown", patched.getName());
        assertEquals(List.of("CS101", "PHYS101"), manager.getStudent("S003").getCourses().stream().sorted().toList());
        assertEquals(2, manager.getStudent("S003").getVersion());
        events.clear();
        Student same = manager.patchStudent("S003", StudentPatch.builder().build());
        assertEquals(2, same.getVersion());
        assertTrue(events.isEmpty(), "empty patch fires no event");
        assertThrows(StudentNotFoundException.class, () -> manager.patchStudent("S999", StudentPatch.builder().age(20).build()));
    }

    // ------------------------------------------------------------------ listing / paging / search

    @Test
    void sortingOptions() {
        addSamples();
        assertEquals(List.of("S001", "S002", "S003", "S004", "S005"), ids(manager.displayAllStudents()));
        assertEquals(List.of("S005", "S003", "S002", "S001", "S004"), ids(manager.displayAllStudents(StudentSortField.AGE, false)));
        assertEquals(List.of("S005", "S002", "S003", "S004", "S001"), ids(manager.displayAllStudents(StudentSortField.GRADE, true)));
        assertEquals(List.of("S005", "S002", "S003", "S001", "S004"), ids(manager.displayAllStudents(StudentSortField.ENROLLMENT_DATE, true)));
        assertEquals(List.of("S005", "S003", "S001", "S004", "S002"),
                ids(manager.displayAllStudents(Comparator.comparing((Student s) -> s.getName().length()).thenComparing(Student::getStudentID).reversed())));
    }

    @Test
    void pagination() {
        addSamples();
        Page<Student> first = manager.getPage(0, 2, StudentSortField.ID, true);
        assertEquals(List.of("S001", "S002"), ids(first.items()));
        assertEquals(3, first.totalPages());
        assertTrue(first.hasNext());
        assertFalse(first.hasPrevious());
        Page<Student> last = manager.getPage(2, 2, StudentSortField.ID, true);
        assertEquals(List.of("S005"), ids(last.items()));
        assertFalse(last.hasNext());
        assertEquals(2, manager.getPage(99, 2, StudentSortField.ID, true).pageIndex(), "clamped to last page");
        assertThrows(IllegalArgumentException.class, () -> manager.getPage(-1, 2, StudentSortField.ID, true));
        assertThrows(IllegalArgumentException.class, () -> manager.getPage(0, 0, StudentSortField.ID, true));
        StudentManagerImpl.shutdownInstance();
        manager = TestSupport.freshManager();
        Page<Student> empty = manager.getPage(0, 10, StudentSortField.NAME, true);
        assertEquals(0, empty.totalItems());
        assertEquals(1, empty.totalPages());
    }

    @Test
    void searchByNameIdCourseAndFuzzy() {
        addSamples();
        assertEquals(List.of("S002"), ids(manager.searchStudents("smith")));
        assertEquals(List.of("S004"), ids(manager.searchStudents("s004")));
        assertEquals(List.of("S001", "S002"), ids(manager.searchStudents("cs1")));
        assertEquals(List.of("S003", "S004"), ids(manager.searchStudents("PHYS101")));
        assertEquals(List.of("S002"), ids(manager.searchStudents("smiht")), "typo tolerant");
        assertEquals(List.of("S005"), ids(manager.searchStudents("Edwrad")));
        assertEquals(5, manager.searchStudents("  ").size());
        assertEquals(5, manager.searchStudents(null).size());
        assertTrue(manager.searchStudents("zzz").isEmpty());
        assertTrue(manager.searchStudents("%").isEmpty(), "wildcards are escaped");
        manager.saveCourse(new Course("CS101", "Introduction to Programming", 6));
        assertEquals(List.of("S001", "S002"), ids(manager.searchStudents("programming")));
    }

    // ------------------------------------------------------------------ statistics

    @Test
    void averagesAndStatistics() {
        assertEquals(0.0, manager.calculateAverageGrade());
        assertEquals(0.0, manager.getCachedAverageGrade());
        addSamples();
        // (92.5 + 78 + 85.25 + 88 + 65.5) / 5 = 81.85
        assertEquals(81.85, manager.calculateAverageGrade());
        assertEquals(81.85, manager.getCachedAverageGrade());
        assertEquals(85.25, manager.calculateAverageGrade("CS101"));
        assertEquals(88.58, manager.calculateAverageGrade(LocalDate.of(2023, 1, 1), null));
        assertEquals(71.75, manager.calculateAverageGrade(null, LocalDate.of(2022, 12, 31)));
        assertEquals(0.0, manager.calculateAverageGrade("NONE100"));

        GradeStatistics stats = manager.getStatistics(s -> true);
        assertEquals(5, stats.count());
        assertEquals(85.25, stats.median());
        assertEquals(65.5, stats.min());
        assertEquals(92.5, stats.max());
        assertEquals(0L, stats.letterDistribution().get("A"));
        assertEquals(1L, stats.letterDistribution().get("A-"));
        assertEquals(1L, stats.letterDistribution().get("D"));
        assertEquals("A", stats.letterDistribution().keySet().iterator().next());
    }

    @Test
    void outliersAreIgnoredInAverage() {
        addSamples();
        manager.addStudent(student("S006", "Outlier Person", 40, 1.0, LocalDate.of(2020, 1, 1)));
        assertEquals(81.85, manager.calculateAverageGrade(), "the 1.0 grade is an outlier");
        assertEquals(68.38, manager.getCachedAverageGrade(), "trigger cache keeps the raw average");
        assertEquals(1, manager.getStatistics(s -> true).outliersExcluded());
    }

    @Test
    void weightedGpa() {
        manager.saveCourse(new Course("CS101", "Programming", 9));
        manager.saveCourse(new Course("MATH201", "Calculus", 3));
        Student s = student("G01", "Gpa Person", 20, 70, LocalDate.of(2023, 9, 1), "CS101", "MATH201");
        s.setCourseGrade("CS101", 95.0);  // 4.0 x 9
        s.setCourseGrade("MATH201", 75.0); // 2.0 x 3
        manager.addStudent(s);
        assertEquals(3.5, manager.calculateGPA("G01"));
        assertThrows(StudentNotFoundException.class, () -> manager.calculateGPA("NOPE1"));
    }

    // ------------------------------------------------------------------ courses

    @Test
    void courseCatalogue() {
        manager.saveCourse(new Course("CS101", "Programming", 6));
        manager.saveCourse(new Course("CS101", "Programming I", 6)); // update
        assertEquals(StudentEvent.Type.COURSES_CHANGED, events.get(0).type());
        assertEquals("Programming I", manager.getAllCourses().get(0).courseName());
        manager.addStudent(student("C01", "Course Person", 20, 50, LocalDate.of(2020, 1, 1), "CS101", "ART100"));
        assertEquals(2, manager.getAllCourses().size(), "ART100 auto-created");
        assertTrue(manager.removeCourse("cs101"));
        assertFalse(manager.removeCourse("CS101"));
        assertEquals(List.of("ART100"), manager.getStudent("C01").getCourses());
    }

    // ------------------------------------------------------------------ CSV + backup

    @Test
    void exportImportRoundTrip(@TempDir Path dir) {
        addSamples();
        Student s = manager.getStudent("S001");
        s.setCourseGrade("CS101", 97.5);
        manager.updateStudent("S001", s);
        Path csv = dir.resolve("out/students.csv");
        manager.exportStudentsToCSV(csv.toString());
        assertTrue(Files.exists(csv));

        StudentManagerImpl.shutdownInstance();
        manager = TestSupport.freshManager();
        manager.addStudentListener(events::add);
        manager.importStudentsFromCSV(csv.toString());
        assertEquals(5, manager.countStudents());
        assertEquals(97.5, manager.getStudent("S001").getCourseGrade("CS101").orElseThrow());
        assertEquals(StudentEvent.Type.IMPORTED, events.get(events.size() - 1).type());
    }

    @Test
    void importValidatesRowsAndHandlesConflicts(@TempDir Path dir) throws Exception {
        addSamples();
        Path csv = dir.resolve("in.csv");
        Files.writeString(csv, String.join("\n",
                "Name,Age,Grade,StudentID,Courses",
                "New Person,20,70,N001,CS101=80;BIO100",
                "Bad Age,12,70,N002,",
                "Bob Smith Updated,40,55,S002,",
                "Bad Grade,20,abc,N003,",
                "New Person,20,70,N001,",
                ",,,,",
                "Generated Id,33,90.5,,"));
        ImportResult skip = manager.importStudents(csv, ConflictStrategy.SKIP);
        assertEquals(2, skip.inserted());
        assertEquals(0, skip.updated());
        assertEquals(4, skip.skipped());
        assertEquals(4, skip.errors().size());
        assertTrue(skip.errors().get(0).toString().startsWith("Line 3"));
        assertEquals("2 added, 0 updated, 4 skipped", skip.summary());
        assertEquals("Bob Smith", manager.getStudent("S002").getName());
        assertEquals(80.0, manager.getStudent("N001").getCourseGrade("CS101").orElseThrow());

        Path second = dir.resolve("second.csv");
        Files.writeString(second, "name,age,grade,studentID\nBob Smith Updated,40,55,S002\nAnother One,25,60,N010\n");
        ImportResult overwrite = manager.importStudents(second, ConflictStrategy.OVERWRITE);
        assertEquals(1, overwrite.updated());
        assertEquals(1, overwrite.inserted());
        assertEquals(2, overwrite.totalImported());
        assertEquals("Bob Smith Updated", manager.getStudent("S002").getName());

        long before = manager.countStudents();
        Path third = dir.resolve("third.csv");
        Files.writeString(third, "name,age,grade,studentID\nBrand New,25,60,N020\nClash Here,40,55,S001\n");
        assertThrows(DuplicateStudentException.class, () -> manager.importStudents(third, ConflictStrategy.FAIL));
        assertEquals(before, manager.countStudents(), "FAIL rolls back the whole import");
        events.clear();
        Path nothing = dir.resolve("nothing.csv");
        Files.writeString(nothing, "name,age,grade,studentID\nBob Smith,22,78,S002\n");
        assertEquals(0, manager.importStudents(nothing, ConflictStrategy.SKIP).totalImported());
        assertTrue(events.isEmpty());
    }

    @Test
    void backupCreatesUsableCopy(@TempDir Path dir) throws Exception {
        addSamples();
        Path target = dir.resolve("backups/b.db");
        manager.backupDatabase(target);
        manager.backupDatabase(target); // overwrite works
        assertTrue(Files.size(target) > 0);
        StudentManagerImpl.shutdownInstance();
        manager = StudentManagerImpl.initialize(DatabaseConfig.sqliteFile(target));
        assertEquals(5, manager.countStudents());
    }

    // ------------------------------------------------------------------ observers + concurrency

    @Test
    void listenerErrorsDoNotBreakOperations() {
        StudentEventListener broken = e -> {
            throw new IllegalStateException("listener bug");
        };
        manager.addStudentListener(broken);
        manager.addStudent(student("L01", "Listener Person", 20, 50, LocalDate.of(2020, 1, 1)));
        assertEquals(1, manager.countStudents());
        manager.removeStudentListener(broken);
        assertThrows(NullPointerException.class, () -> manager.addStudentListener(null));
    }

    @Test
    void concurrentWritersAndReaders() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            final int n = i;
            futures.add(pool.submit(() -> manager.addStudent(
                    student("T" + String.format("%03d", n), "Thread Person", 20 + n % 50, n, LocalDate.of(2020, 1, 1), "CS101"))));
            futures.add(pool.submit(() -> manager.displayAllStudents().size()));
            futures.add(pool.submit(() -> manager.searchStudents("thread").size()));
        }
        for (Future<?> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();
        assertEquals(40, manager.countStudents());
        assertEquals(40, manager.displayAllStudents().stream().filter(s -> s.isEnrolledIn("CS101")).count());
        assertEquals(40, events.size());
    }

    private static List<String> ids(List<Student> list) {
        return list.stream().map(Student::getStudentID).collect(Collectors.toList());
    }

    @SuppressWarnings("unused")
    private static String randomId() {
        return "R" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }
}
