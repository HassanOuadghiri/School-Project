package com.sms.exception;

/**
 * Thrown when user supplied data violates a business rule (name format, age range, ...).
 * Carries the name of the offending field so the GUI can highlight it.
 */
public class ValidationException extends StudentManagementException {

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;

    /** Name of the field that failed validation (e.g. {@code "age"}). */
    private final String field;

    /**
     * Creates a validation exception.
     *
     * @param field   name of the invalid field
     * @param message user friendly explanation
     */
    public ValidationException(String field, String message) {
        super(message);
        this.field = field;
    }

    /**
     * Returns the name of the invalid field.
     *
     * @return the field name, never {@code null}
     */
    public String getField() {
        return field;
    }
}
