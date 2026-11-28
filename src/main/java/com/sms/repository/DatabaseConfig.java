package com.sms.repository;

import java.nio.file.Path;
import java.util.Objects;

/**
 * Immutable connection settings.
 *
 * @param jdbcUrl             JDBC URL
 * @param username            user name (ignored by SQLite, may be {@code null})
 * @param password            password (ignored by SQLite, may be {@code null})
 * @param poolSize            maximum number of pooled connections (≥ 1)
 * @param queryTimeoutSeconds timeout applied to every statement (≥ 1)
 */
public record DatabaseConfig(String jdbcUrl, String username, String password, int poolSize, int queryTimeoutSeconds) {

    /** Default pool size. */
    public static final int DEFAULT_POOL_SIZE = 4;
    /** Default statement timeout in seconds. */
    public static final int DEFAULT_QUERY_TIMEOUT = 15;

    /**
     * Validating constructor.
     *
     * @throws IllegalArgumentException if the URL is blank or a number is out of range
     */
    public DatabaseConfig {
        Objects.requireNonNull(jdbcUrl, "jdbcUrl");
        if (jdbcUrl.isBlank()) {
            throw new IllegalArgumentException("jdbcUrl must not be blank");
        }
        if (poolSize < 1) {
            throw new IllegalArgumentException("poolSize must be >= 1");
        }
        if (queryTimeoutSeconds < 1) {
            throw new IllegalArgumentException("queryTimeoutSeconds must be >= 1");
        }
    }

    /**
     * Configuration for an SQLite database file.
     *
     * @param file path of the database file (created if missing)
     * @return the configuration
     */
    public static DatabaseConfig sqliteFile(Path file) {
        return new DatabaseConfig("jdbc:sqlite:" + file.toAbsolutePath(), null, null,
                DEFAULT_POOL_SIZE, DEFAULT_QUERY_TIMEOUT);
    }

    /**
     * Configuration for a named, shared-cache, in-memory SQLite database (used by the tests).
     * The database lives as long as at least one pooled connection is open.
     *
     * @param name unique name of the database
     * @return the configuration
     */
    public static DatabaseConfig inMemory(String name) {
        return new DatabaseConfig("jdbc:sqlite:file:" + name + "?mode=memory&cache=shared", null, null,
                DEFAULT_POOL_SIZE, DEFAULT_QUERY_TIMEOUT);
    }

    /**
     * Returns the vendor derived from the URL.
     *
     * @return the vendor
     */
    public DatabaseVendor vendor() {
        return DatabaseVendor.fromJdbcUrl(jdbcUrl);
    }

    /**
     * Tells whether this is an in-memory SQLite database.
     *
     * @return {@code true} for in-memory URLs
     */
    public boolean isInMemory() {
        return jdbcUrl.contains("mode=memory") || jdbcUrl.equals("jdbc:sqlite::memory:");
    }

    /**
     * Hides the password.
     *
     * @return safe string representation
     */
    @Override
    public String toString() {
        return "DatabaseConfig[" + jdbcUrl + ", pool=" + poolSize + ", timeout=" + queryTimeoutSeconds + "s]";
    }
}
