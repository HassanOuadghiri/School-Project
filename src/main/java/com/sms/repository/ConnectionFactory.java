package com.sms.repository;

import java.sql.Connection;

/**
 * Abstraction over "where do connections come from". Implementations must be thread-safe.
 * Closing a connection obtained from the factory returns it to the factory (it is not necessarily
 * closed physically).
 */
public interface ConnectionFactory extends AutoCloseable {

    /**
     * Obtains a connection.
     *
     * @return an open connection with auto-commit enabled
     * @throws com.sms.exception.DatabaseConnectionException if no connection can be provided
     */
    Connection getConnection();

    /**
     * Returns the configuration used by this factory.
     *
     * @return the configuration
     */
    DatabaseConfig getConfig();

    /**
     * Closes every physical connection. Further {@link #getConnection()} calls fail.
     */
    @Override
    void close();
}
