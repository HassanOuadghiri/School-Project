package com.sms.repository;

import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Maps the current row of a {@link ResultSet} to an object.
 *
 * @param <T> mapped type
 */
@FunctionalInterface
public interface RowMapper<T> {

    /**
     * Maps one row. Must not call {@link ResultSet#next()}.
     *
     * @param rs result set positioned on a row
     * @return the mapped object
     * @throws SQLException on column access errors
     */
    T map(ResultSet rs) throws SQLException;
}
