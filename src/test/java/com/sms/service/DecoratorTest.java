package com.sms.service;

import com.sms.domain.Course;
import com.sms.domain.Student;
import com.sms.domain.StudentPatch;
import com.sms.domain.StudentSortField;
import com.sms.exception.StudentNotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static com.sms.service.TestSupport.student;
import static org.junit.jupiter.api.Assertions.*;

class DecoratorTest {

    private StudentManagerImpl impl;
    private CachingStudentManager caching;
    private LoggingStudentManager logging;

    @BeforeEach
    void setUp() {
        impl = TestSupport.freshManager();
        caching = new CachingStudentManager(impl);
        logging = new LoggingStudentManager(caching);
    }

    @AfterEach
    void tearDown() {
        StudentManagerImpl.shutdownInstance();
    }

    @Test
    void fullChainForwardsEveryOperation(@TempDir Path dir) {
        StudentManager m = logging;
        assertSame(caching, logging.getDelegate());
        m.addStudent(student("D01", "Deco Rator", 20, 80, LocalDate.of(2023, 1, 1), "CS101"));
        m.addStudents(List.of(student("D02", "Second Person", 25, 60, LocalDate.of(2022, 1, 1))));
        Student s = m.getStudent("D01");
        s.setAge(21);
        m.updateStudent("D01", s);
        assertEquals(70, m.patchStudent("D02", StudentPatch.builder().grade(70).build()).getGrade());
        assertEquals(2, m.countStudents());
        assertEquals(2, m.displayAllStudents().size());
        assertEquals(1, m.getPage(0, 1, StudentSortField.NAME, true).items().size());
        assertEquals(1, m.searchStudents("deco").size());
        assertEquals(75.0, m.calculateAverageGrade());
        assertEquals(75.0, m.getCachedAverageGrade());
        assertEquals(2, m.getStatistics(x -> true).count());
        assertEquals(2.7, m.calculateGPA("D01"));
        m.saveCourse(new Course("MATH201", "Calculus", 4));
        assertEquals(2, m.getAllCourses().size());
        assertTrue(m.removeCourse("MATH201"));
        assertEquals(1, m.getHistory("D01").size());
        Path csv = dir.resolve("deco.csv");
        assertEquals(2, m.exportStudents(csv));
        assertEquals(0, m.importStudents(csv, ConflictStrategy.SKIP).inserted());
        m.backupDatabase(dir.resolve("deco.db"));
        AtomicInteger seen = new AtomicInteger();
        StudentEventListener l = e -> seen.incrementAndGet();
        m.addStudentListener(l);
        m.removeStudent("D02");
        m.removeStudentListener(l);
        assertEquals(1, seen.get());
        assertTrue(m.findStudent("D02").isEmpty());

        Map<String, LoggingStudentManager.Metric> metrics = logging.getMetrics();
        assertEquals(1, metrics.get("addStudent").calls());
        assertTrue(metrics.get("displayAllStudents").calls() >= 1);
        assertTrue(logging.metricsReport().contains("removeStudent"));
    }

    @Test
    void loggingRecordsFailures() {
        assertThrows(StudentNotFoundException.class, () -> logging.removeStudent("NOPE1"));
        LoggingStudentManager.Metric metric = logging.getMetrics().get("removeStudent");
        assertEquals(1, metric.calls());
        assertEquals(1, metric.failures());
        assertTrue(metric.maxMillis() >= metric.avgMillis());
    }

    @Test
    void cacheHitsAndInvalidation() {
        caching.addStudent(student("K01", "Cache Person", 20, 80, LocalDate.of(2023, 1, 1)));
        caching.displayAllStudents();
        caching.displayAllStudents();
        assertEquals(1, caching.getHitCount());
        assertEquals(1, caching.getMissCount());

        // returned lists are copies: mutating them does not affect the cache
        caching.displayAllStudents().get(0).setName("Hacked Name");
        assertEquals("Cache Person", caching.displayAllStudents().get(0).getName());

        // a write that bypasses the decorator still invalidates through the observer
        impl.addStudent(student("K02", "Direct Write", 30, 60, LocalDate.of(2023, 1, 1)));
        assertEquals(2, caching.displayAllStudents().size());
        assertEquals(2, caching.countStudents());
        assertEquals(2, caching.countStudents());
        assertEquals(0, caching.getAllCourses().size());
        caching.getAllCourses();

        caching.removeStudent("K02");
        assertEquals(1, caching.countStudents());
        Student k = caching.getStudent("K01");
        k.setGrade(90);
        caching.updateStudent("K01", k);
        assertEquals(90, caching.displayAllStudents().get(0).getGrade());
        caching.patchStudent("K01", StudentPatch.builder().grade(91).build());
        assertEquals(91, caching.displayAllStudents().get(0).getGrade());
        caching.saveCourse(new Course("BIO100", "Biology", 3));
        assertEquals(1, caching.getAllCourses().size());
        caching.removeCourse("BIO100");
        assertEquals(0, caching.getAllCourses().size());
        caching.addStudents(List.of(student("K03", "Batch Person", 30, 60, LocalDate.of(2023, 1, 1))));
        assertEquals(2, caching.countStudents());
        caching.invalidate();
        caching.invalidate();
    }

    @Test
    void cacheIsInvalidatedEvenWhenWriteFails() {
        caching.countStudents();
        assertThrows(StudentNotFoundException.class, () -> caching.removeStudent("NOPE1"));
        long misses = caching.getMissCount();
        caching.countStudents();
        assertEquals(misses + 1, caching.getMissCount());
    }

    @Test
    void importThroughCacheInvalidates(@TempDir Path dir) throws Exception {
        assertEquals(0, caching.countStudents());
        Path csv = dir.resolve("c.csv");
        java.nio.file.Files.writeString(csv, "name,age,grade\nImported Person,20,50\n");
        assertEquals(1, caching.importStudents(csv, ConflictStrategy.SKIP).inserted());
        assertEquals(1, caching.countStudents());
    }
}
