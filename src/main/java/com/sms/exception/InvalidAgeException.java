package com.sms.exception;

/**
 * Thrown when an age is outside the allowed range of 18 to 100.
 */
public class InvalidAgeException extends ValidationException {

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message user friendly explanation of what is wrong
     */
    public InvalidAgeException(String message) {
        super("age", message);
    }
}
