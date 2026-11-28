package com.sms.exception;

/**
 * Thrown by an update when the record was changed by someone else in the meantime
 * (optimistic locking based on the {@code version} column).
 */
public class StaleStudentException extends StudentManagementException {

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param studentId       the student being updated
     * @param expectedVersion the version the caller loaded
     * @param actualVersion   the version currently stored
     */
    public StaleStudentException(String studentId, int expectedVersion, int actualVersion) {
        super("Student '" + studentId + "' was modified by another user (expected version "
                + expectedVersion + " but found " + actualVersion + "). Reload and try again.");
    }

    /**
     * Reloading the record and repeating the edit is the normal recovery path.
     *
     * @return always {@code true}
     */
    @Override
    public boolean isRetryable() {
        return true;
    }
}
