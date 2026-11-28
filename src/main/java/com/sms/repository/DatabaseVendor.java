package com.sms.repository;

import java.util.Locale;

/**
 * Database products the persistence layer is designed for. Only SQLite ships with migration
 * scripts; the others are recognised so that adding their scripts under
 * {@code db/migration/<folder>/} is all that is needed to switch (all DAO SQL is portable ANSI SQL).
 */
public enum DatabaseVendor {
    /** SQLite (default, embedded). */
    SQLITE("sqlite"),
    /** PostgreSQL. */
    POSTGRESQL("postgresql"),
    /** MySQL / MariaDB. */
    MYSQL("mysql");

    /** Folder below {@code db/migration} containing this vendor's scripts. */
    private final String migrationFolder;

    /**
     * Creates a vendor constant.
     *
     * @param migrationFolder folder name below {@code db/migration}
     */
    DatabaseVendor(String migrationFolder) {
        this.migrationFolder = migrationFolder;
    }

    /**
     * Detects the vendor from a JDBC URL.
     *
     * @param jdbcUrl e.g. {@code jdbc:sqlite:data/students.db}
     * @return the vendor
     * @throws IllegalArgumentException if the URL belongs to an unsupported database
     */
    public static DatabaseVendor fromJdbcUrl(String jdbcUrl) {
        String url = jdbcUrl == null ? "" : jdbcUrl.toLowerCase(Locale.ROOT);
        if (url.startsWith("jdbc:sqlite:")) {
            return SQLITE;
        }
        if (url.startsWith("jdbc:postgresql:")) {
            return POSTGRESQL;
        }
        if (url.startsWith("jdbc:mysql:") || url.startsWith("jdbc:mariadb:")) {
            return MYSQL;
        }
        throw new IllegalArgumentException("Unsupported JDBC URL: " + jdbcUrl);
    }

    /**
     * Returns the classpath folder with this vendor's migration scripts.
     *
     * @return e.g. {@code db/migration/sqlite}
     */
    public String migrationPath() {
        return "db/migration/" + migrationFolder;
    }
}
