package com.sms.repository;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * Functional interface for a unit of JDBC work executed by the {@link TransactionManager}.
 * Unlike {@link java.util.function.Function} it may throw {@link SQLException}.
 *
 * @param <T> result type
 */
@FunctionalInterface
public interface SqlWork<T> {

    /**
     * Executes the work.
     *
     * @param connection connection bound to the current transaction
     * @return the result
     * @throws SQLException on database errors (translated and rolled back by the caller)
     */
    T execute(Connection connection) throws SQLException;
}
