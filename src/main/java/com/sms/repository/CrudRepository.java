package com.sms.repository;

import java.util.List;
import java.util.Optional;

/**
 * Generic repository contract (Repository pattern). Implementations run on the connection bound
 * by the {@link TransactionManager}, so the caller decides the transaction boundaries.
 *
 * @param <T>  entity type
 * @param <ID> primary key type
 */
public interface CrudRepository<T, ID> {

    /**
     * Inserts a new entity.
     *
     * @param entity the entity
     * @throws java.sql.SQLException on errors, e.g. a duplicate key
     */
    void insert(T entity) throws java.sql.SQLException;

    /**
     * Updates an existing entity.
     *
     * @param entity the entity
     * @return {@code true} if a row was updated
     * @throws java.sql.SQLException on errors
     */
    boolean update(T entity) throws java.sql.SQLException;

    /**
     * Deletes by primary key.
     *
     * @param id the key
     * @return {@code true} if a row was deleted
     * @throws java.sql.SQLException on errors
     */
    boolean deleteById(ID id) throws java.sql.SQLException;

    /**
     * Finds by primary key.
     *
     * @param id the key
     * @return the entity or empty
     * @throws java.sql.SQLException on errors
     */
    Optional<T> findById(ID id) throws java.sql.SQLException;

    /**
     * Returns all entities.
     *
     * @return every entity
     * @throws java.sql.SQLException on errors
     */
    List<T> findAll() throws java.sql.SQLException;

    /**
     * Counts entities.
     *
     * @return number of rows
     * @throws java.sql.SQLException on errors
     */
    long count() throws java.sql.SQLException;

    /**
     * Tells whether an entity exists.
     *
     * @param id the key
     * @return {@code true} if present
     * @throws java.sql.SQLException on errors
     */
    default boolean existsById(ID id) throws java.sql.SQLException {
        return findById(id).isPresent();
    }
}
