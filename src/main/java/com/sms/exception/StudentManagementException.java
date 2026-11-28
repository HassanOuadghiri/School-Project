package com.sms.exception;

/**
 * Root of the application's exception hierarchy.
 *
 * <p>All custom exceptions are unchecked so that the service API stays clean, while callers
 * that care (the GUI controller, the CSV importer) can still catch a precise sub-type:</p>
 *
 * <pre>
 * StudentManagementException
 *  ├── ValidationException            (bad user input)
 *  │    ├── InvalidNameException
 *  │    ├── InvalidAgeException
 *  │    ├── InvalidGradeException
 *  │    ├── InvalidStudentIdException
 *  │    ├── InvalidEnrollmentDateException
 *  │    └── InvalidCourseException
 *  ├── DataAccessException            (wrapped {@link java.sql.SQLException})
 *  │    ├── DatabaseConnectionException
 *  │    ├── DataIntegrityException
 *  │    └── QueryTimeoutException      (transient - safe to retry)
 *  ├── DuplicateStudentException      (logical error)
 *  ├── StudentNotFoundException       (logical error)
 *  ├── StaleStudentException          (optimistic-lock version conflict)
 *  └── CsvException                   (file I/O or parsing problem)
 * </pre>
 */
public class StudentManagementException extends RuntimeException {

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;

    /**
     * Creates an exception with a message.
     *
     * @param message human readable description of the problem
     */
    public StudentManagementException(String message) {
        super(message);
    }

    /**
     * Creates an exception with a message and the underlying cause.
     *
     * @param message human readable description of the problem
     * @param cause   the original exception
     */
    public StudentManagementException(String message, Throwable cause) {
        super(message, cause);
    }

    /**
     * Tells whether repeating the failed operation may succeed (for example after a lock was released).
     * The GUI uses this to offer a "Retry" button.
     *
     * @return {@code true} if the operation can reasonably be retried
     */
    public boolean isRetryable() {
        return false;
    }
}
