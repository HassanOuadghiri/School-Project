package com.sms.exception;

/**
 * Thrown when a CSV file cannot be read/written or is structurally broken (e.g. missing header).
 * Row level problems during import do not throw; they are collected in
 * {@link com.sms.service.ImportResult}.
 */
public class CsvException extends StudentManagementException {

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;

    /** 1-based line number where the problem was detected, or 0 if not line related. */
    private final int lineNumber;

    /**
     * Creates the exception.
     *
     * @param message    description of the problem
     * @param lineNumber 1-based line number, 0 if unknown
     * @param cause      underlying cause (may be {@code null})
     */
    public CsvException(String message, int lineNumber, Throwable cause) {
        super(lineNumber > 0 ? "Line " + lineNumber + ": " + message : message, cause);
        this.lineNumber = lineNumber;
    }

    /**
     * Returns the line where the problem occurred.
     *
     * @return the 1-based line number or 0
     */
    public int getLineNumber() {
        return lineNumber;
    }
}
