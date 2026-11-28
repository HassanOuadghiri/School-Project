package com.sms.exception;

/**
 * Thrown when a course code, course name or credit value is invalid.
 */
public class InvalidCourseException extends ValidationException {

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message user friendly explanation of what is wrong
     */
    public InvalidCourseException(String message) {
        super("courses", message);
    }
}
