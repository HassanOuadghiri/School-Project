package com.sms.exception;

import java.sql.SQLException;

/**
 * Thrown when a statement violates a constraint (primary key, CHECK, FOREIGN KEY, NOT NULL).
 */
public class DataIntegrityException extends DataAccessException {

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message description of the failed operation
     * @param cause   the original SQL exception (may be {@code null})
     */
    public DataIntegrityException(String message, SQLException cause) {
        super(message, cause);
    }

}
