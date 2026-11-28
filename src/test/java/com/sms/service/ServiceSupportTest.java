package com.sms.service;

import com.sms.domain.Student;
import com.sms.exception.CsvException;
import com.sms.exception.DataAccessException;
import com.sms.exception.QueryTimeoutException;
import com.sms.exception.StudentNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static com.sms.service.TestSupport.student;
import static org.junit.jupiter.api.Assertions.*;

class ServiceSupportTest {

    @Test
    void pageArithmetic() {
        Page<String> p = new Page<>(List.of("a", "b"), 1, 2, 5);
        assertEquals(3, p.totalPages());
        assertTrue(p.hasNext());
        assertTrue(p.hasPrevious());
        assertEquals(List.of(1, 1), p.map(String::length).items());
        assertThrows(IllegalArgumentException.class, () -> new Page<>(List.of(), -1, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> new Page<>(List.of(), 0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new Page<>(List.of(), 0, 1, -1));
    }

    @Test
    void eventsFactories() {
        StudentEvent e = StudentEvent.of(StudentEvent.Type.ADDED, "X1");
        assertEquals(1, e.count());
        assertNotNull(e.timestamp());
        StudentEvent b = StudentEvent.bulk(StudentEvent.Type.IMPORTED, 7);
        assertNull(b.studentId());
        assertEquals(7, b.count());
        assertEquals(ConflictStrategy.SKIP, ConflictStrategy.valueOf("SKIP"));
    }

    @Test
    void retryPolicyRetriesOnlyTransientErrors() {
        AtomicInteger calls = new AtomicInteger();
        RetryPolicy policy = new RetryPolicy(3, Duration.ofMillis(1));
        assertEquals("ok", policy.execute("op", () -> {
            if (calls.incrementAndGet() < 3) {
                throw new QueryTimeoutException("busy", null);
            }
            return "ok";
        }));
        assertEquals(3, calls.get());

        calls.set(0);
        assertThrows(QueryTimeoutException.class, () -> policy.run("op", () -> {
            calls.incrementAndGet();
            throw new QueryTimeoutException("always busy", null);
        }));
        assertEquals(3, calls.get());

        calls.set(0);
        assertThrows(DataAccessException.class, () -> policy.run("op", () -> {
            calls.incrementAndGet();
            throw new DataAccessException("permanent");
        }));
        assertEquals(1, calls.get());
        assertThrows(StudentNotFoundException.class, () -> policy.run("op", () -> {
            throw new StudentNotFoundException("X");
        }));
        assertEquals(1, RetryPolicy.NONE.getMaxAttempts());
        assertThrows(IllegalArgumentException.class, () -> new RetryPolicy(0, Duration.ZERO));
    }

    @Test
    void retrySleepIsInterruptible() {
        Thread.currentThread().interrupt();
        AtomicInteger calls = new AtomicInteger();
        RetryPolicy policy = new RetryPolicy(2, Duration.ofSeconds(10));
        long start = System.nanoTime();
        assertEquals(2, (int) policy.execute("op", () -> {
            if (calls.incrementAndGet() == 1) {
                throw new QueryTimeoutException("busy", null);
            }
            return 2;
        }));
        assertTrue(Thread.interrupted(), "interrupt flag restored");
        assertTrue(System.nanoTime() - start < 5_000_000_000L);
    }

    @Test
    void analytics() {
        List<Student> list = TestSupport.sampleStudents();
        Map<String, Integer> hist = StudentAnalytics.gradeHistogram(list, 10);
        assertEquals(10, hist.size());
        assertEquals(1, hist.get("90-100"));
        assertEquals(2, hist.get("80-89"));
        assertEquals(Map.of("CS101", 85.25, "MATH201", 90.25, "PHYS101", 86.63), StudentAnalytics.averageByCourse(list));
        Map<Integer, Double> byYear = StudentAnalytics.averageByEnrollmentYear(list);
        assertEquals(List.of(2021, 2022, 2023, 2024), List.copyOf(byYear.keySet()));
        assertEquals(88.88, byYear.get(2023));
        assertEquals(65.5, StudentAnalytics.averageByEnrollmentMonth(list).get(YearMonth.of(2021, 9)));
        assertEquals(11, StudentAnalytics.letterDistribution(List.of()).size());
        GradeStatistics empty = StudentAnalytics.summarize(List.of());
        assertEquals(0, empty.count());
        assertEquals(0.0, empty.mean());
        assertEquals(3, StudentAnalytics.gradeHistogram(list, 40).size());
        assertTrue(StudentAnalytics.enrolledBetween(null, null).test(list.get(0)));
        assertFalse(StudentAnalytics.inCourse("CS101").test(list.get(4)));
    }

    @Test
    void csvMapperFormatsAndParses(@TempDir Path dir) throws Exception {
        Student s = student("C01", "Anne-Marie Smith", 33, 77.5, LocalDate.of(2022, 5, 6), "CS101", "MATH201");
        s.setCourseGrade("CS101", 88.0);
        assertEquals(List.of("C01", "Anne-Marie Smith", "33", "77.50", "2022-05-06", "CS101=88.0;MATH201"), StudentCsvMapper.toFields(s));

        Path file = dir.resolve("x.csv");
        StudentCsvMapper.write(file, List.of(s));
        StudentCsvMapper.ParsedFile parsed = StudentCsvMapper.read(file);
        assertEquals(1, parsed.rows().size());
        assertEquals(2, parsed.rows().get(0).lineNumber());
        Student back = parsed.rows().get(0).student();
        assertEquals(s.getName(), back.getName());
        assertEquals(88.0, back.getCourseGrade("CS101").orElseThrow());

        // BOM, short rows, bad course grade
        StudentCsvMapper.ParsedFile p2 = StudentCsvMapper.parse("﻿name,age,grade,courses\nJo Lee,20,50\nAl Ray,20,50,CS101=abc\n");
        assertEquals(1, p2.rows().size());
        assertEquals(1, p2.errors().size());
        assertEquals(3, p2.errors().get(0).lineNumber());

        assertThrows(CsvException.class, () -> StudentCsvMapper.parse(""));
        CsvException missing = assertThrows(CsvException.class, () -> StudentCsvMapper.parse("name,age\nJo,20"));
        assertTrue(missing.getMessage().contains("grade"));
        CsvException notFound = assertThrows(CsvException.class, () -> StudentCsvMapper.read(dir.resolve("none.csv")));
        assertTrue(notFound.getMessage().contains("file not found"));
        Files.createDirectory(dir.resolve("isdir.csv"));
        assertThrows(CsvException.class, () -> StudentCsvMapper.write(dir.resolve("isdir.csv"), List.of(s)));
        assertThrows(CsvException.class, () -> StudentCsvMapper.read(dir.resolve("isdir.csv")));
    }
}
