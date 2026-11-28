package com.sms.exception;

import java.sql.SQLException;

/**
 * Thrown when a database connection cannot be opened, or the pool is exhausted or closed.
 */
public class DatabaseConnectionException extends DataAccessException {

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message description of the failed operation
     * @param cause   the original SQL exception (may be {@code null})
     */
    public DatabaseConnectionException(String message, SQLException cause) {
        super(message, cause);
    }

    /**
     * Connection problems are often temporary (file locked by another process, pool busy).
     *
     * @return always {@code true}
     */
    @Override
    public boolean isRetryable() {
        return true;
    }
}
