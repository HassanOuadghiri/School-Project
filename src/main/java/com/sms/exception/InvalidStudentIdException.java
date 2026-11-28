package com.sms.exception;

/**
 * Thrown when a student ID is blank or not alphanumeric.
 */
public class InvalidStudentIdException extends ValidationException {

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message user friendly explanation of what is wrong
     */
    public InvalidStudentIdException(String message) {
        super("studentID", message);
    }
}
