package com.sms.exception;

/**
 * Thrown when a student name is empty, too long or contains characters other than letters, spaces and hyphens.
 */
public class InvalidNameException extends ValidationException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message user friendly explanation of what is wrong
     */
    public InvalidNameException(String message) {
        super("name", message);
    }
}
