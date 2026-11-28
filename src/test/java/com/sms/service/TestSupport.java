package com.sms.service;

import com.sms.domain.Student;
import com.sms.repository.DatabaseConfig;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Shared helpers: a fresh singleton on a private in-memory database, and sample students.
 */
final class TestSupport {

    private TestSupport() {
    }

    static StudentManagerImpl freshManager() {
        StudentManagerImpl.shutdownInstance();
        return StudentManagerImpl.initialize(DatabaseConfig.inMemory("test-" + UUID.randomUUID()));
    }

    static Student student(String id, String name, int age, double grade, LocalDate date, String... courses) {
        return new Student(id, name, age, grade, date, List.of(courses));
    }

    static List<Student> sampleStudents() {
        return List.of(
                student("S001", "Alice Johnson", 20, 92.5, LocalDate.of(2023, 9, 1), "CS101", "MATH201"),
                student("S002", "Bob Smith", 22, 78.0, LocalDate.of(2022, 9, 1), "CS101"),
                student("S003", "Charlie Brown", 25, 85.25, LocalDate.of(2023, 2, 1), "PHYS101"),
                student("S004", "Diana Prince", 19, 88.0, LocalDate.of(2024, 9, 1), "MATH201", "PHYS101"),
                student("S005", "Edward Norton", 30, 65.5, LocalDate.of(2021, 9, 1)));
    }
}
