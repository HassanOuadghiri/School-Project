package com.sms.repository;

import com.sms.exception.DatabaseConnectionException;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Small, thread-safe connection pool built on a {@link BlockingQueue}.
 *
 * <ul>
 *     <li>Physical connections are created lazily up to {@link DatabaseConfig#poolSize()}.</li>
 *     <li>Callers receive a dynamic {@link Proxy}; calling {@code close()} on it resets the connection
 *     (rollback of an unfinished transaction, auto-commit on) and returns it to the pool.</li>
 *     <li>If all connections are busy, callers wait up to {@value #ACQUIRE_TIMEOUT_SECONDS} seconds and
 *     then get a {@link DatabaseConnectionException}.</li>
 *     <li>For SQLite every connection enables {@code PRAGMA foreign_keys} (needed for
 *     {@code ON DELETE CASCADE}), a busy timeout and, for file databases, WAL journaling so readers do
 *     not block writers.</li>
 * </ul>
 *
 * <p>One physical connection is opened eagerly: for a shared in-memory SQLite database this keeps
 * the database alive for the lifetime of the pool.</p>
 */
public class PooledConnectionFactory implements ConnectionFactory {

    /** Logger of this class. */
    private static final Logger LOG = Logger.getLogger(PooledConnectionFactory.class.getName());

    /** Maximum time a caller waits for a free connection. */
    public static final int ACQUIRE_TIMEOUT_SECONDS = 10;

    /** Connection settings. */
    private final DatabaseConfig config;
    /** Idle physical connections. */
    private final BlockingQueue<Connection> idle = new LinkedBlockingQueue<>();
    /** Every physical connection ever created (for shutdown). */
    private final List<Connection> all = new CopyOnWriteArrayList<>();
    /** Number of physical connections created. */
    private final AtomicInteger created = new AtomicInteger();
    /** Number of connections currently lent out. */
    private final AtomicInteger inUse = new AtomicInteger();
    /** Whether the pool/manager has been closed. */
    private final AtomicBoolean closed = new AtomicBoolean();

    /**
     * Creates the pool and opens the first connection.
     *
     * @param config connection settings
     * @throws DatabaseConnectionException if the first connection cannot be opened
     */
    public PooledConnectionFactory(DatabaseConfig config) {
        this.config = config;
        idle.add(createPhysical());
        LOG.info(() -> "Connection pool started: " + config);
    }

    @Override
    public DatabaseConfig getConfig() {
        return config;
    }

    @Override
    public Connection getConnection() {
        if (closed.get()) {
            throw new DatabaseConnectionException("Connection pool is closed", null);
        }
        Connection physical = idle.poll();
        if (physical == null && created.get() < config.poolSize()) {
            physical = tryCreateExtra();
        }
        if (physical == null) {
            try {
                physical = idle.poll(ACQUIRE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new DatabaseConnectionException("Interrupted while waiting for a connection", null);
            }
            if (physical == null) {
                throw new DatabaseConnectionException(
                        "No database connection available within " + ACQUIRE_TIMEOUT_SECONDS + "s", null);
            }
        }
        physical = ensureValid(physical);
        inUse.incrementAndGet();
        return wrap(physical);
    }

    /**
     * Creates an extra connection if the pool is still below its maximum size (race-free).
     *
     * @return a new connection, or {@code null} if the pool is full
     */
    private Connection tryCreateExtra() {
        while (true) {
            int current = created.get();
            if (current >= config.poolSize()) {
                return null;
            }
            if (created.compareAndSet(current, current + 1)) {
                try {
                    return openPhysical();
                } catch (RuntimeException e) {
                    created.decrementAndGet();
                    throw e;
                }
            }
        }
    }

    /**
     * Opens a physical connection and counts it.
     *
     * @return the connection
     */
    private Connection createPhysical() {
        created.incrementAndGet();
        try {
            return openPhysical();
        } catch (RuntimeException e) {
            created.decrementAndGet();
            throw e;
        }
    }

    /**
     * Opens a physical connection and applies the SQLite pragmas.
     *
     * @return the connection
     */
    private Connection openPhysical() {
        try {
            Properties props = new Properties();
            if (config.username() != null) {
                props.setProperty("user", config.username());
            }
            if (config.password() != null) {
                props.setProperty("password", config.password());
            }
            Connection c = DriverManager.getConnection(config.jdbcUrl(), props);
            if (config.vendor() == DatabaseVendor.SQLITE) {
                try (Statement st = c.createStatement()) {
                    st.execute("PRAGMA foreign_keys = ON");
                    st.execute("PRAGMA busy_timeout = 5000");
                    if (!config.isInMemory()) {
                        st.execute("PRAGMA journal_mode = WAL");
                    }
                }
            }
            all.add(c);
            LOG.fine(() -> "Opened physical connection #" + all.size());
            return c;
        } catch (SQLException e) {
            throw new DatabaseConnectionException("Cannot connect to " + config.jdbcUrl(), e);
        }
    }

    /**
     * Replaces a connection that was closed underneath us.
     *
     * @param physical connection taken from the pool
     * @return the same connection, or a new one if it was closed
     */
    private Connection ensureValid(Connection physical) {
        try {
            if (!physical.isClosed()) {
                return physical;
            }
        } catch (SQLException ignored) {
            // treat as broken
        }
        all.remove(physical);
        LOG.warning("Replacing a broken pooled connection");
        return openPhysical();
    }

    /**
     * Wraps a physical connection in a pool-aware proxy.
     *
     * @param physical the connection
     * @return the proxy handed to callers
     */
    private Connection wrap(Connection physical) {
        InvocationHandler handler = new PooledHandler(physical);
        return (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(), new Class<?>[]{Connection.class}, handler);
    }

    /**
     * Resets a connection and puts it back into the pool (or closes it if the pool is closed).
     *
     * @param physical the connection
     */
    private void release(Connection physical) {
        inUse.decrementAndGet();
        try {
            if (!physical.getAutoCommit()) {
                physical.rollback();
                physical.setAutoCommit(true);
            }
        } catch (SQLException e) {
            LOG.log(Level.WARNING, "Could not reset connection, discarding it", e);
            closeQuietly(physical);
            all.remove(physical);
            created.decrementAndGet();
            return;
        }
        if (closed.get()) {
            closeQuietly(physical);
        } else {
            idle.offer(physical);
        }
    }

    /**
     * Number of connections currently lent out.
     *
     * @return active connection count
     */
    public int getActiveCount() {
        return inUse.get();
    }

    /**
     * Number of physical connections created so far.
     *
     * @return created connection count
     */
    public int getCreatedCount() {
        return created.get();
    }

    /**
     * Tells whether {@link #close()} has been called.
     *
     * @return {@code true} once closed
     */
    public boolean isClosed() {
        return closed.get();
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            all.forEach(PooledConnectionFactory::closeQuietly);
            all.clear();
            idle.clear();
            LOG.info("Connection pool closed");
        }
    }

    /**
     * Closes a connection, ignoring errors.
     *
     * @param c the connection
     */
    private static void closeQuietly(Connection c) {
        try {
            c.close();
        } catch (SQLException e) {
            LOG.log(Level.FINE, "Ignoring error while closing connection", e);
        }
    }

    /** Proxy handler: intercepts close()/isClosed(), forwards everything else. */
    private final class PooledHandler implements InvocationHandler {
        /** The physical connection behind the proxy. */
        private final Connection physical;
        /** Whether this proxy was already closed (returned to the pool). */
        private boolean returned;

        /**
         * Creates the handler.
         *
         * @param physical the pooled physical connection
         */
        PooledHandler(Connection physical) {
            this.physical = physical;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            switch (method.getName()) {
                case "close":
                    if (!returned) {
                        returned = true;
                        release(physical);
                    }
                    return null;
                case "isClosed":
                    return returned || physical.isClosed();
                case "unwrap":
                    if (args != null && args.length == 1 && ((Class<?>) args[0]).isInstance(physical)) {
                        return physical;
                    }
                    break;
                case "equals":
                    return proxy == args[0];
                case "hashCode":
                    return System.identityHashCode(proxy);
                case "toString":
                    return "PooledConnection[" + physical + "]";
                default:
                    break;
            }
            if (returned) {
                throw new SQLException("Connection has already been returned to the pool");
            }
            try {
                return method.invoke(physical, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }
    }
}
