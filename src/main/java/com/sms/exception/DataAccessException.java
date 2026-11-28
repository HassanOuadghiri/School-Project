package com.sms.exception;

import java.sql.SQLException;

/**
 * Unchecked wrapper around {@link SQLException}. Keeps the SQL state and vendor error code so that
 * callers can make decisions without depending on JDBC types.
 *
 * @see com.sms.repository.SqlExceptionTranslator
 */
public class DataAccessException extends StudentManagementException {

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;

    /** SQLSTATE reported by the driver, may be {@code null}. */
    private final String sqlState;
    /** Vendor specific error code (SQLite result code). */
    private final int vendorCode;

    /**
     * Creates the exception from a driver error.
     *
     * @param message description of the failed operation
     * @param cause   the original SQL exception
     */
    public DataAccessException(String message, SQLException cause) {
        super(message + (cause != null ? ": " + cause.getMessage() : ""), cause);
        this.sqlState = cause != null ? cause.getSQLState() : null;
        this.vendorCode = cause != null ? cause.getErrorCode() : 0;
    }

    /**
     * Creates the exception without an SQL cause (for example a configuration problem).
     *
     * @param message description of the problem
     */
    public DataAccessException(String message) {
        super(message);
        this.sqlState = null;
        this.vendorCode = 0;
    }

    /**
     * Returns the SQLSTATE of the original error.
     *
     * @return the SQL state or {@code null}
     */
    public String getSqlState() {
        return sqlState;
    }

    /**
     * Returns the vendor (SQLite) error code of the original error.
     *
     * @return the vendor code, {@code 0} if unknown
     */
    public int getVendorCode() {
        return vendorCode;
    }
}
