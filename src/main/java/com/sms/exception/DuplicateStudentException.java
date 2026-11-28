package com.sms.exception;

/**
 * Thrown when a student with the same ID already exists.
 */
public class DuplicateStudentException extends StudentManagementException {

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;

    /** The conflicting ID. */
    private final String studentId;

    /**
     * Creates the exception.
     *
     * @param studentId the ID that is already in use
     */
    public DuplicateStudentException(String studentId) {
        super("A student with ID '" + studentId + "' already exists");
        this.studentId = studentId;
    }

    /**
     * Returns the conflicting ID.
     *
     * @return the student ID
     */
    public String getStudentId() {
        return studentId;
    }
}
