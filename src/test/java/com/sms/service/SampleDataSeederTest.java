package com.sms.service;

import com.sms.domain.Student;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SampleDataSeederTest {

    @AfterEach
    void tearDown() {
        StudentManagerImpl.shutdownInstance();
    }

    @Test
    void generatesValidDeterministicData() {
        List<Student> a = SampleDataSeeder.generateStudents(100, 1);
        List<Student> b = SampleDataSeeder.generateStudents(100, 1);
        assertEquals(100, a.size());
        assertEquals(a.get(50).getName(), b.get(50).getName());
        assertEquals("STU0001", a.get(0).getStudentID());
        assertTrue(a.stream().allMatch(s -> !s.getCourses().isEmpty() && s.getCourses().size() <= 3));
        assertEquals(SampleDataSeeder.COURSE_COUNT, SampleDataSeeder.courses().size());
    }

    @Test
    void seedsOnlyEmptyDatabase() {
        StudentManagerImpl m = TestSupport.freshManager();
        assertEquals(SampleDataSeeder.DEFAULT_STUDENTS, SampleDataSeeder.seedIfEmpty(m));
        assertEquals(0, SampleDataSeeder.seedIfEmpty(m));
        assertEquals(SampleDataSeeder.DEFAULT_STUDENTS, m.countStudents());
        assertEquals(SampleDataSeeder.COURSE_COUNT, m.getAllCourses().size());
    }
}
