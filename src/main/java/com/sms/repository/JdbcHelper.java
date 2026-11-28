package com.sms.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * Tiny JDBC template: every statement is a {@link PreparedStatement} with bound parameters
 * (protection against SQL injection), has a query timeout, and is closed with try-with-resources.
 * Uses the connection bound by the {@link TransactionManager}.
 */
public class JdbcHelper {

    /** Provides the connection of the current unit of work. */
    private final TransactionManager tx;
    /** Timeout applied to each statement. */
    private final int queryTimeoutSeconds;

    /**
     * Creates the helper.
     *
     * @param tx                  transaction manager providing the current connection
     * @param queryTimeoutSeconds timeout applied to each statement
     */
    public JdbcHelper(TransactionManager tx, int queryTimeoutSeconds) {
        this.tx = tx;
        this.queryTimeoutSeconds = queryTimeoutSeconds;
    }

    /**
     * Runs a query and maps every row.
     *
     * @param sql    SQL with {@code ?} placeholders
     * @param mapper row mapper
     * @param params parameter values
     * @param <T>    element type
     * @return mapped rows (possibly empty)
     * @throws SQLException on errors
     */
    public <T> List<T> query(String sql, RowMapper<T> mapper, Object... params) throws SQLException {
        try (PreparedStatement ps = prepare(sql, params); ResultSet rs = ps.executeQuery()) {
            List<T> result = new ArrayList<>();
            while (rs.next()) {
                result.add(mapper.map(rs));
            }
            return result;
        }
    }

    /**
     * Runs a query expected to return at most one row.
     *
     * @param sql    SQL
     * @param mapper row mapper
     * @param params parameters
     * @param <T>    type
     * @return first row or empty
     * @throws SQLException on errors
     */
    public <T> Optional<T> queryOne(String sql, RowMapper<T> mapper, Object... params) throws SQLException {
        List<T> rows = query(sql, mapper, params);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    /**
     * Executes INSERT/UPDATE/DELETE.
     *
     * @param sql    SQL
     * @param params parameters
     * @return affected row count
     * @throws SQLException on errors
     */
    public int update(String sql, Object... params) throws SQLException {
        try (PreparedStatement ps = prepare(sql, params)) {
            return ps.executeUpdate();
        }
    }

    /**
     * Executes the same statement for many items using JDBC batching.
     *
     * @param sql       SQL
     * @param items     items to bind
     * @param binder    converts one item to its parameter values
     * @param <T>       item type
     * @return total affected rows
     * @throws SQLException on errors
     */
    public <T> int batch(String sql, List<T> items, Function<T, Object[]> binder) throws SQLException {
        if (items.isEmpty()) {
            return 0;
        }
        Connection c = tx.currentConnection();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setQueryTimeout(queryTimeoutSeconds);
            for (T item : items) {
                bind(ps, binder.apply(item));
                ps.addBatch();
            }
            int total = 0;
            for (int n : ps.executeBatch()) {
                total += Math.max(n, 0);
            }
            return total;
        }
    }

    /**
     * Prepares a statement on the current connection with timeout and parameters.
     *
     * @param sql    SQL text
     * @param params parameter values
     * @return the prepared statement (caller closes it)
     * @throws SQLException on errors
     */
    private PreparedStatement prepare(String sql, Object... params) throws SQLException {
        PreparedStatement ps = tx.currentConnection().prepareStatement(sql);
        try {
            ps.setQueryTimeout(queryTimeoutSeconds);
            bind(ps, params);
            return ps;
        } catch (SQLException e) {
            ps.close();
            throw e;
        }
    }

    /**
     * Binds parameters; {@link java.time.LocalDate} values are stored as ISO text.
     *
     * @param ps     statement
     * @param params values ({@code null} becomes SQL NULL)
     * @throws SQLException on binding errors
     */
    private static void bind(PreparedStatement ps, Object... params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            Object p = params[i];
            if (p == null) {
                ps.setNull(i + 1, Types.NULL);
            } else if (p instanceof LocalDate) {
                ps.setString(i + 1, p.toString()); // ISO-8601, sorts correctly as text
            } else {
                ps.setObject(i + 1, p);
            }
        }
    }
}
