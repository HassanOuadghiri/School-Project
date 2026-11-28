package com.sms.exception;

/**
 * Thrown when a grade is outside 0.0 - 100.0, is not a number or has more than two decimal places.
 */
public class InvalidGradeException extends ValidationException {

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message user friendly explanation of what is wrong
     */
    public InvalidGradeException(String message) {
        super("grade", message);
    }
}
