package com.sms.exception;

/**
 * Thrown when an operation refers to a student ID that does not exist.
 */
public class StudentNotFoundException extends StudentManagementException {

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;

    /** The missing ID. */
    private final String studentId;

    /**
     * Creates the exception.
     *
     * @param studentId the ID that could not be found
     */
    public StudentNotFoundException(String studentId) {
        super("No student found with ID '" + studentId + "'");
        this.studentId = studentId;
    }

    /**
     * Returns the missing ID.
     *
     * @return the student ID
     */
    public String getStudentId() {
        return studentId;
    }
}
