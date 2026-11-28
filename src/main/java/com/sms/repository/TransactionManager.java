package com.sms.repository;

import com.sms.exception.StudentManagementException;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Runs {@link SqlWork} inside a JDBC transaction and binds the transaction's connection to the
 * current thread, so that repositories taking part in the same unit of work share it
 * (see {@link #currentConnection()}).
 *
 * <ul>
 *     <li>{@link #inTransaction(SqlWork)}: auto-commit off, commit on success, rollback on any
 *     exception. A nested call joins the outer transaction.</li>
 *     <li>{@link #withConnection(String, SqlWork)}: plain auto-commit connection for reads.</li>
 * </ul>
 * {@link SQLException}s are translated with {@link SqlExceptionTranslator}.
 */
public class TransactionManager {

    /** Logger of this class. */
    private static final Logger LOG = Logger.getLogger(TransactionManager.class.getName());

    /** Connection pool. */
    private final ConnectionFactory connectionFactory;
    /** Connection bound to the current thread's unit of work. */
    private final ThreadLocal<Connection> current = new ThreadLocal<>();

    /**
     * Creates a transaction manager.
     *
     * @param connectionFactory source of connections
     */
    public TransactionManager(ConnectionFactory connectionFactory) {
        this.connectionFactory = Objects.requireNonNull(connectionFactory, "connectionFactory");
    }

    /**
     * Executes work atomically.
     *
     * @param operation description used in error messages and logs
     * @param work      the work
     * @param <T>       result type
     * @return the work's result
     * @throws com.sms.exception.DataAccessException on SQL errors (after rollback)
     * @throws StudentManagementException            re-thrown unchanged after rollback
     */
    public <T> T inTransaction(String operation, SqlWork<T> work) {
        Connection existing = current.get();
        if (existing != null) {
            return run(operation, work, existing); // join the outer transaction
        }
        try (Connection c = connectionFactory.getConnection()) {
            c.setAutoCommit(false);
            current.set(c);
            try {
                T result = work.execute(c);
                c.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                rollback(c, operation);
                throw e;
            } finally {
                current.remove();
            }
        } catch (SQLException e) {
            throw SqlExceptionTranslator.translate(operation, e);
        }
    }

    /**
     * Same as {@link #inTransaction(String, SqlWork)} with a generic operation name.
     *
     * @param work the work
     * @param <T>  result type
     * @return the result
     */
    public <T> T inTransaction(SqlWork<T> work) {
        return inTransaction("Database transaction", work);
    }

    /**
     * Executes read-only work on an auto-commit connection (or the current transaction's connection).
     *
     * @param operation description used in error messages
     * @param work      the work
     * @param <T>       result type
     * @return the result
     */
    public <T> T withConnection(String operation, SqlWork<T> work) {
        Connection existing = current.get();
        if (existing != null) {
            return run(operation, work, existing);
        }
        try (Connection c = connectionFactory.getConnection()) {
            current.set(c);
            try {
                return work.execute(c);
            } finally {
                current.remove();
            }
        } catch (SQLException e) {
            throw SqlExceptionTranslator.translate(operation, e);
        }
    }

    /**
     * Runs work on an existing connection, translating SQL errors.
     *
     * @param operation description
     * @param work      the work
     * @param c         connection of the current unit of work
     * @param <T>       result type
     * @return the result
     */
    private static <T> T run(String operation, SqlWork<T> work, Connection c) {
        try {
            return work.execute(c);
        } catch (SQLException e) {
            throw SqlExceptionTranslator.translate(operation, e);
        }
    }

    /**
     * Returns the connection bound to the current thread.
     *
     * @return the connection
     * @throws IllegalStateException if called outside {@code inTransaction}/{@code withConnection}
     */
    public Connection currentConnection() {
        Connection c = current.get();
        if (c == null) {
            throw new IllegalStateException("No connection bound to thread " + Thread.currentThread().getName());
        }
        return c;
    }

    /**
     * Tells whether the current thread is inside a unit of work.
     *
     * @return {@code true} if a connection is bound
     */
    public boolean isActive() {
        return current.get() != null;
    }

    /**
     * Returns the underlying connection factory.
     *
     * @return the factory
     */
    public ConnectionFactory getConnectionFactory() {
        return connectionFactory;
    }

    /**
     * Rolls back, logging (not throwing) a failure of the rollback itself.
     *
     * @param c         the connection
     * @param operation description for the log
     */
    private static void rollback(Connection c, String operation) {
        try {
            c.rollback();
            LOG.warning(() -> "Rolled back transaction: " + operation);
        } catch (SQLException e) {
            LOG.log(Level.SEVERE, "Rollback failed for " + operation, e);
        }
    }
}
