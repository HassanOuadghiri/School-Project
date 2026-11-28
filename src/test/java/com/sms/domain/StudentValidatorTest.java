package com.sms.domain;

import com.sms.exception.InvalidCourseException;
import com.sms.exception.InvalidEnrollmentDateException;
import com.sms.exception.InvalidGradeException;
import com.sms.exception.InvalidNameException;
import com.sms.exception.InvalidStudentIdException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class StudentValidatorTest {

    @Test
    void names() {
        assertEquals("Jean-Luc Picard", StudentValidator.validateName(" Jean-Luc   Picard "));
        for (String bad : new String[]{null, "", "   ", "A", "John3", "John_Smith", "O'Brien", "John  -Smith", "-John", "John-"}) {
            assertThrows(InvalidNameException.class, () -> StudentValidator.validateName(bad), String.valueOf(bad));
            assertFalse(StudentValidator.isValidName(bad));
        }
        assertThrows(InvalidNameException.class, () -> StudentValidator.validateName("A".repeat(101)));
        assertTrue(StudentValidator.isValidName("Al"));
    }

    @Test
    void grades() {
        assertThrows(InvalidGradeException.class, () -> StudentValidator.validateGrade(Double.NaN));
        assertThrows(InvalidGradeException.class, () -> StudentValidator.validateGrade(Double.POSITIVE_INFINITY));
        assertThrows(InvalidGradeException.class, () -> StudentValidator.validateGrade(-0.01));
        assertTrue(StudentValidator.isValidGrade(12.5));
        assertTrue(StudentValidator.isValidGrade(12.50));
        assertFalse(StudentValidator.isValidGrade(12.505));
    }

    @Test
    void ids() {
        assertEquals("ABC", StudentValidator.validateStudentId(" abc "));
        assertThrows(InvalidStudentIdException.class, () -> StudentValidator.validateStudentId(null));
        assertThrows(InvalidStudentIdException.class, () -> StudentValidator.validateStudentId("AB"));
        assertThrows(InvalidStudentIdException.class, () -> StudentValidator.validateStudentId("A".repeat(37)));
        assertFalse(StudentValidator.isValidStudentId("AB-12"));
        assertTrue(StudentValidator.isValidStudentId("S123456789AB"));
    }

    @Test
    void dates() {
        assertThrows(InvalidEnrollmentDateException.class, () -> StudentValidator.validateEnrollmentDate(null));
        assertThrows(InvalidEnrollmentDateException.class, () -> StudentValidator.validateEnrollmentDate(LocalDate.of(1899, 12, 31)));
        assertEquals(StudentValidator.MIN_ENROLLMENT_DATE, StudentValidator.validateEnrollmentDate(StudentValidator.MIN_ENROLLMENT_DATE));
    }

    @Test
    void courses() {
        assertEquals("MATH-201", StudentValidator.validateCourseCode("math-201"));
        assertEquals("BIO220L", StudentValidator.validateCourseCode("bio220l"));
        assertThrows(InvalidCourseException.class, () -> StudentValidator.validateCourseCode(" "));
        assertThrows(InvalidCourseException.class, () -> StudentValidator.validateCourseCode("101CS"));
        assertTrue(StudentValidator.isValidCourseCode("CS101"));
        assertFalse(StudentValidator.isValidCourseCode("C1"));
        assertEquals(5, StudentValidator.validateCredits(5));
        assertThrows(InvalidCourseException.class, () -> StudentValidator.validateCredits(0));
        assertThrows(InvalidCourseException.class, () -> StudentValidator.validateCredits(31));
    }
}
