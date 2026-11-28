package com.sms.exception;

import java.sql.SQLException;

/**
 * Thrown when a query timed out or the database was busy/locked. The operation can be retried.
 */
public class QueryTimeoutException extends DataAccessException {

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message description of the failed operation
     * @param cause   the original SQL exception (may be {@code null})
     */
    public QueryTimeoutException(String message, SQLException cause) {
        super(message, cause);
    }

    /**
     * Busy/locked situations usually resolve themselves.
     *
     * @return always {@code true}
     */
    @Override
    public boolean isRetryable() {
        return true;
    }
}
