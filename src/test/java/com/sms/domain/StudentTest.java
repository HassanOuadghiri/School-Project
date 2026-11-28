package com.sms.domain;

import com.sms.exception.InvalidAgeException;
import com.sms.exception.InvalidCourseException;
import com.sms.exception.InvalidEnrollmentDateException;
import com.sms.exception.InvalidGradeException;
import com.sms.exception.InvalidNameException;
import com.sms.exception.InvalidStudentIdException;
import com.sms.exception.ValidationException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class StudentTest {

    private static Student sample() {
        return new Student("ABC123", "Jane Doe", 21, 88.5, LocalDate.of(2023, 9, 1), List.of("cs101", "MATH201"));
    }

    @Test
    void basicConstructorGeneratesIdAndUsesToday() {
        Student s = new Student("John Smith", 30, 75.25);
        assertTrue(s.getStudentID().startsWith(StudentIdGenerator.PREFIX));
        assertEquals(LocalDate.now(), s.getEnrollmentDate());
        assertTrue(s.getCourses().isEmpty());
        assertEquals(0, s.getVersion());
    }

    @Test
    void fullConstructorNormalisesValues() {
        Student s = new Student("abc123", "  Jane   Doe ", 21, 88.5, LocalDate.of(2023, 9, 1), List.of("cs101", "CS101", "math201"));
        assertEquals("ABC123", s.getStudentID());
        assertEquals("Jane Doe", s.getName());
        assertEquals(List.of("CS101", "MATH201"), s.getCourses());
    }

    @Test
    void blankIdIsGenerated() {
        Student s = new Student("  ", "Jane Doe", 21, 88.5, LocalDate.of(2023, 9, 1), null);
        assertTrue(StudentValidator.isValidStudentId(s.getStudentID()));
    }

    @Test
    void settersValidate() {
        Student s = sample();
        assertThrows(InvalidNameException.class, () -> s.setName("J@ne"));
        assertThrows(InvalidAgeException.class, () -> s.setAge(17));
        assertThrows(InvalidAgeException.class, () -> s.setAge(101));
        assertThrows(InvalidGradeException.class, () -> s.setGrade(100.01));
        assertThrows(InvalidGradeException.class, () -> s.setGrade(50.123));
        assertThrows(InvalidStudentIdException.class, () -> s.setStudentID("a b"));
        assertThrows(InvalidEnrollmentDateException.class, () -> s.setEnrollmentDate(LocalDate.now().plusDays(1)));
        assertThrows(IllegalArgumentException.class, () -> s.setVersion(-1));
        // unchanged after failed attempts
        assertEquals("Jane Doe", s.getName());
        assertEquals(21, s.getAge());
    }

    @Test
    void boundaryValuesAreAccepted() {
        Student s = sample();
        s.setAge(18);
        s.setAge(100);
        s.setGrade(0.0);
        s.setGrade(100.0);
        s.setGrade(99.99);
        s.setName("Anne-Marie de Vries");
        s.setName("Zoë Łukasiewicz");
        s.setEnrollmentDate(LocalDate.now());
        assertEquals(LocalDate.now(), s.getEnrollmentDate());
    }

    @Test
    void validationExceptionCarriesField() {
        ValidationException e = assertThrows(ValidationException.class, () -> sample().setAge(5));
        assertEquals("age", e.getField());
        assertFalse(e.isRetryable());
    }

    @Test
    void courseManagement() {
        Student s = sample();
        assertTrue(s.addCourse("phys101"));
        assertFalse(s.addCourse("PHYS101"));
        assertTrue(s.isEnrolledIn("phys101"));
        assertTrue(s.removeCourse("Phys101"));
        assertFalse(s.removeCourse("PHYS101"));
        assertFalse(s.removeCourse(null));
        assertFalse(s.isEnrolledIn(null));
        assertThrows(InvalidCourseException.class, () -> s.addCourse("not a course"));
    }

    @Test
    void getCoursesReturnsDefensiveCopy() {
        Student s = sample();
        s.getCourses().add("HACK999");
        assertEquals(2, s.getCourses().size());
    }

    @Test
    void courseGrades() {
        Student s = sample();
        s.setCourseGrade("cs101", 91.0);
        assertEquals(91.0, s.getCourseGrade("CS101").orElseThrow());
        assertTrue(s.getCourseGrade("MATH201").isEmpty());
        assertTrue(s.getCourseGrade(null).isEmpty());
        assertThrows(InvalidCourseException.class, () -> s.setCourseGrade("BIO100", 50.0));
        assertThrows(UnsupportedOperationException.class, () -> s.getCourseGrades().put("X", 1.0));
        s.setCourseGrade("CS101", null);
        assertTrue(s.getCourseGrade("CS101").isEmpty());
        s.setCourseGrade("CS101", 70.0);
        s.removeCourse("CS101");
        assertTrue(s.getCourseGrades().isEmpty());
    }

    @Test
    void setCoursesDropsGradesOfRemovedCourses() {
        Student s = sample();
        s.setCourseGrade("CS101", 80.0);
        s.setCourseGrade("MATH201", 90.0);
        s.setCourses(List.of("MATH201"));
        assertEquals(Map.of("MATH201", 90.0), s.getCourseGrades());
        s.setCourses(null);
        assertTrue(s.getCourses().isEmpty());
    }

    @Test
    void gpaFromOverallGrade() {
        Student s = sample(); // 88.5 -> B+ -> 3.3
        assertEquals(3.3, s.calculateGPA());
        assertEquals("B+", s.getLetterGrade());
    }

    @Test
    void gpaFromCourseGradesEqualAndWeighted() {
        Student s = sample();
        s.setCourseGrade("CS101", 95.0);   // 4.0
        s.setCourseGrade("MATH201", 75.0); // 2.0
        assertEquals(3.0, s.calculateGPA());
        // CS101 weighted 3x: (4*3 + 2*1) / 4 = 3.5
        assertEquals(3.5, s.calculateGPA(Map.of("CS101", 3, "MATH201", 1)));
        // non-positive weight counts as 1
        assertEquals(3.0, s.calculateGPA(Map.of("CS101", 0)));
        assertThrows(NullPointerException.class, () -> s.calculateGPA(null));
    }

    @Test
    void displayInfoContainsAllDetails() {
        Student s = sample();
        s.setCourseGrade("CS101", 91.0);
        String info = s.displayInfo();
        assertTrue(info.contains("ABC123"));
        assertTrue(info.contains("Jane Doe"));
        assertTrue(info.contains("88.50"));
        assertTrue(info.contains("B+"));
        assertTrue(info.contains("01 Sep 2023"));
        assertTrue(info.contains("CS101 [91.00], MATH201"));
        Student none = new Student("X1Y", "No Courses", 20, 50, LocalDate.of(2020, 1, 1), List.of());
        assertTrue(none.displayInfo().contains("(none)"));
    }

    @Test
    void equalsAndHashCodeUseIdOnly() {
        Student a = sample();
        Student b = new Student("abc123", "Other Name", 50, 10, LocalDate.of(2000, 1, 1), List.of());
        Student c = new Student("XYZ999", "Jane Doe", 21, 88.5, LocalDate.of(2023, 9, 1), List.of());
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, c);
        assertNotEquals(a, null);
        assertNotEquals(a, "ABC123");
        assertEquals(a, a);
        Set<Student> set = new HashSet<>(List.of(a, b, c));
        assertEquals(2, set.size());
    }

    @Test
    void copyIsDeepAndKeepsVersion() {
        Student s = sample();
        s.setCourseGrade("CS101", 60.0);
        s.setVersion(4);
        Student copy = s.copy();
        assertEquals(s, copy);
        assertEquals(4, copy.getVersion());
        assertEquals(60.0, copy.getCourseGrade("CS101").orElseThrow());
        copy.addCourse("BIO100");
        assertFalse(s.isEnrolledIn("BIO100"));
    }

    @Test
    void toStringIsCompact() {
        assertEquals("Student[ABC123, Jane Doe, 21, 88.50]", sample().toString());
    }
}
