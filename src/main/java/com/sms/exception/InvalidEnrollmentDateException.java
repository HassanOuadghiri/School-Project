package com.sms.exception;

/**
 * Thrown when an enrollment date is missing, lies in the future or is unrealistically old.
 */
public class InvalidEnrollmentDateException extends ValidationException {

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message user friendly explanation of what is wrong
     */
    public InvalidEnrollmentDateException(String message) {
        super("enrollmentDate", message);
    }
}
