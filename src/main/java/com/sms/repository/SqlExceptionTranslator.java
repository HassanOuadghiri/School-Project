package com.sms.repository;

import com.sms.exception.DataAccessException;
import com.sms.exception.DataIntegrityException;
import com.sms.exception.DatabaseConnectionException;
import com.sms.exception.QueryTimeoutException;

import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.SQLNonTransientConnectionException;
import java.sql.SQLTimeoutException;
import java.sql.SQLTransientConnectionException;

/**
 * Translates low-level {@link SQLException}s into the application's
 * {@link DataAccessException} hierarchy, using the JDBC exception sub-class, the SQLSTATE and the
 * SQLite result code. This keeps JDBC details out of the service and UI layers.
 */
public final class SqlExceptionTranslator {

    /** SQLite primary result code: database busy. */
    static final int SQLITE_BUSY = 5;
    /** SQLite primary result code: table locked. */
    static final int SQLITE_LOCKED = 6;
    /** SQLite primary result code: interrupted. */
    static final int SQLITE_INTERRUPT = 9;
    /** SQLite primary result code: unable to open the database file. */
    static final int SQLITE_CANTOPEN = 14;
    /** SQLite primary result code: constraint violation. */
    static final int SQLITE_CONSTRAINT = 19;

    /** Utility class - not instantiable. */
    private SqlExceptionTranslator() {
    }

    /**
     * Translates an exception.
     *
     * @param operation short description of what was attempted (used in the message)
     * @param e         the driver exception
     * @return the matching unchecked exception (never {@code null})
     */
    public static DataAccessException translate(String operation, SQLException e) {
        int primaryCode = e.getErrorCode() & 0xFF; // extended SQLite codes keep the primary code in the low byte
        String state = e.getSQLState() == null ? "" : e.getSQLState();
        String msg = e.getMessage() == null ? "" : e.getMessage();

        if (e instanceof SQLTimeoutException || primaryCode == SQLITE_BUSY || primaryCode == SQLITE_LOCKED
                || primaryCode == SQLITE_INTERRUPT || msg.contains("SQLITE_BUSY") || msg.contains("SQLITE_LOCKED")) {
            return new QueryTimeoutException(operation + " timed out (database busy)", e);
        }
        if (e instanceof SQLIntegrityConstraintViolationException || primaryCode == SQLITE_CONSTRAINT
                || state.startsWith("23") || msg.contains("SQLITE_CONSTRAINT")) {
            return new DataIntegrityException(operation + " violates a database constraint", e);
        }
        if (e instanceof SQLNonTransientConnectionException || e instanceof SQLTransientConnectionException
                || primaryCode == SQLITE_CANTOPEN || state.startsWith("08")) {
            return new DatabaseConnectionException(operation + " failed: database unavailable", e);
        }
        return new DataAccessException(operation + " failed", e);
    }
}
