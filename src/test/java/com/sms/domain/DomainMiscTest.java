package com.sms.domain;

import com.sms.exception.InvalidAgeException;
import com.sms.exception.InvalidCourseException;
import com.sms.exception.InvalidEnrollmentDateException;
import com.sms.exception.InvalidGradeException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class DomainMiscTest {

    @Test
    void gradeScaleBoundaries() {
        assertEquals(GradeScale.A, GradeScale.fromPercentage(100));
        assertEquals(GradeScale.A, GradeScale.fromPercentage(93));
        assertEquals(GradeScale.A_MINUS, GradeScale.fromPercentage(92.99));
        assertEquals(GradeScale.D, GradeScale.fromPercentage(60));
        assertEquals(GradeScale.F, GradeScale.fromPercentage(59.99));
        assertEquals(GradeScale.F, GradeScale.fromPercentage(-5));
        assertEquals("B-", GradeScale.B_MINUS.getLetter());
        assertEquals(80.0, GradeScale.B_MINUS.getMinimumPercentage());
        assertEquals(2.7, GradeScale.B_MINUS.getPoints());
    }

    @Test
    void idGeneratorProducesUniqueValidIds() {
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < 5000; i++) {
            String id = StudentIdGenerator.INSTANCE.get();
            assertEquals(1 + StudentIdGenerator.RANDOM_LENGTH, id.length());
            assertTrue(StudentValidator.isValidStudentId(id));
            ids.add(id);
        }
        assertEquals(5000, ids.size());
    }

    @Test
    void courseRecordValidates() {
        Course c = new Course("cs101", "  Intro  ", 5);
        assertEquals("CS101", c.courseCode());
        assertEquals("Intro", c.courseName());
        assertEquals("CS101 - Intro (5 cr)", c.displayLabel());
        assertEquals("CS101", new Course("CS101", null, 3).courseName());
        assertThrows(InvalidCourseException.class, () -> new Course("CS101", "x".repeat(121), 3));
        assertThrows(InvalidCourseException.class, () -> new Course("CS101", "ok", 0));
        assertThrows(InvalidCourseException.class, () -> new Course("bad code", "ok", 3));
    }

    @Test
    void sortFieldComparators() {
        Student a = new Student("A01", "Bob Brown", 30, 70, LocalDate.of(2022, 1, 1), List.of());
        Student b = new Student("B01", "alice Adams", 20, 90, LocalDate.of(2023, 1, 1), List.of());
        Student c = new Student("C01", "Carl Clark", 25, 80, LocalDate.of(2021, 1, 1), List.of());
        List<Student> list = new ArrayList<>(List.of(a, b, c));
        list.sort(StudentSortField.NAME.comparator());
        assertEquals(List.of(b, a, c), list);
        list.sort(StudentSortField.AGE.comparator(false));
        assertEquals(List.of(a, c, b), list);
        list.sort(StudentSortField.GRADE.comparator(true));
        assertEquals(List.of(a, c, b), list);
        list.sort(StudentSortField.ENROLLMENT_DATE.comparator());
        assertEquals(List.of(c, a, b), list);
        list.sort(StudentSortField.ID.comparator(false));
        assertEquals(List.of(c, b, a), list);
        assertEquals("Grade", StudentSortField.GRADE.toString());
        assertEquals("grade", StudentSortField.GRADE.sqlColumn());
    }

    @Test
    void factoryCreatesAndParses() {
        StudentFactory f = new StudentFactory(() -> "FIXED1");
        assertEquals("FIXED1", f.create("Jane Doe", 20, 50).getStudentID());
        assertEquals("FIXED1", f.create(null, "Jane Doe", 20, 50, LocalDate.of(2020, 1, 1), null).getStudentID());
        assertEquals("OWN1", f.create("own1", "Jane Doe", 20, 50, LocalDate.of(2020, 1, 1), List.of("CS101")).getStudentID());

        Student s = StudentFactory.getDefault().fromStrings("", "Jane Doe", " 21 ", "88,5", "01/09/2023", "CS101; math201 ,,");
        assertEquals(21, s.getAge());
        assertEquals(88.5, s.getGrade());
        assertEquals(LocalDate.of(2023, 9, 1), s.getEnrollmentDate());
        assertEquals(List.of("CS101", "MATH201"), s.getCourses());

        assertEquals(LocalDate.of(2023, 9, 1), StudentFactory.parseDate("01.09.2023"));
        assertEquals(LocalDate.of(2023, 9, 1), StudentFactory.parseDate("2023-09-01"));
        assertEquals(LocalDate.now(), StudentFactory.parseDate(" "));
        assertEquals(LocalDate.now(), StudentFactory.parseDate(null));
        assertThrows(InvalidEnrollmentDateException.class, () -> StudentFactory.parseDate("Sept 1st"));
        assertThrows(InvalidAgeException.class, () -> StudentFactory.parseAge("twenty"));
        assertThrows(InvalidAgeException.class, () -> StudentFactory.parseAge(null));
        assertThrows(InvalidGradeException.class, () -> StudentFactory.parseGrade("A+"));
        assertThrows(InvalidGradeException.class, () -> StudentFactory.parseGrade(null));
        assertTrue(StudentFactory.parseCourses(null).isEmpty());
        assertEquals(List.of("A1", "B2", "C3"), StudentFactory.parseCourses("A1|B2,C3"));
        assertThrows(NullPointerException.class, () -> new StudentFactory(null));
    }

    @Test
    void patchChangesOnlyGivenFields() {
        Student original = new Student("P01", "Jane Doe", 21, 80, LocalDate.of(2022, 2, 2), List.of("CS101", "MATH201"));
        StudentPatch empty = StudentPatch.builder().build();
        assertTrue(empty.isEmpty());
        assertEquals(original.getName(), empty.applyTo(original).getName());

        StudentPatch p = StudentPatch.builder().grade(95).addCourse("PHYS101").removeCourse("CS101").build();
        assertFalse(p.isEmpty());
        Student patched = p.applyTo(original);
        assertEquals(95, patched.getGrade());
        assertEquals("Jane Doe", patched.getName());
        assertEquals(List.of("MATH201", "PHYS101"), patched.getCourses());
        assertEquals(80, original.getGrade(), "original untouched");

        Student all = StudentPatch.builder().name("John Roe").age(40).enrollmentDate(LocalDate.of(2020, 1, 1))
                .courses(List.of("BIO100")).build().applyTo(original);
        assertEquals("John Roe", all.getName());
        assertEquals(40, all.getAge());
        assertEquals(LocalDate.of(2020, 1, 1), all.getEnrollmentDate());
        assertEquals(List.of("BIO100"), all.getCourses());
        assertTrue(StudentPatch.builder().courses(null).build().applyTo(original).getCourses().isEmpty());

        assertThrows(InvalidAgeException.class, () -> StudentPatch.builder().age(10).build().applyTo(original));
        assertThrows(NullPointerException.class, () -> p.applyTo(null));
        assertTrue(p.getGrade().isPresent());
        assertTrue(p.getName().isEmpty());
        assertTrue(p.getAge().isEmpty());
        assertTrue(p.getEnrollmentDate().isEmpty());
    }
}
