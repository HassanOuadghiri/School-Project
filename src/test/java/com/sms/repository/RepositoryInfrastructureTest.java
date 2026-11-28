package com.sms.repository;

import com.sms.exception.DataAccessException;
import com.sms.exception.DataIntegrityException;
import com.sms.exception.DatabaseConnectionException;
import com.sms.exception.QueryTimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.SQLNonTransientConnectionException;
import java.sql.SQLTimeoutException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class RepositoryInfrastructureTest {

    private PooledConnectionFactory factory;
    private TransactionManager tx;

    @BeforeEach
    void setUp() {
        factory = new PooledConnectionFactory(DatabaseConfig.inMemory("infra-" + UUID.randomUUID()));
        tx = new TransactionManager(factory);
    }

    @AfterEach
    void tearDown() {
        factory.close();
    }

    @Test
    void configValidationAndHelpers() {
        assertThrows(IllegalArgumentException.class, () -> new DatabaseConfig(" ", null, null, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new DatabaseConfig("jdbc:sqlite:x", null, null, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> new DatabaseConfig("jdbc:sqlite:x", null, null, 1, 0));
        assertThrows(NullPointerException.class, () -> new DatabaseConfig(null, null, null, 1, 1));
        DatabaseConfig secret = new DatabaseConfig("jdbc:postgresql://h/db", "u", "pw", 2, 3);
        assertFalse(secret.toString().contains("pw"));
        assertEquals(DatabaseVendor.POSTGRESQL, secret.vendor());
        assertFalse(secret.isInMemory());
        assertTrue(new DatabaseConfig("jdbc:sqlite::memory:", null, null, 1, 1).isInMemory());
        assertTrue(DatabaseConfig.sqliteFile(Path.of("x.db")).jdbcUrl().startsWith("jdbc:sqlite:"));
    }

    @Test
    void vendorDetection() {
        assertEquals(DatabaseVendor.SQLITE, DatabaseVendor.fromJdbcUrl("jdbc:sqlite:test.db"));
        assertEquals(DatabaseVendor.MYSQL, DatabaseVendor.fromJdbcUrl("jdbc:mysql://localhost/db"));
        assertEquals(DatabaseVendor.MYSQL, DatabaseVendor.fromJdbcUrl("jdbc:mariadb://localhost/db"));
        assertEquals("db/migration/sqlite", DatabaseVendor.SQLITE.migrationPath());
        assertThrows(IllegalArgumentException.class, () -> DatabaseVendor.fromJdbcUrl("jdbc:oracle:thin"));
        assertThrows(IllegalArgumentException.class, () -> DatabaseVendor.fromJdbcUrl(null));
    }

    @Test
    void poolReusesConnectionsAndTracksUsage() throws SQLException {
        assertEquals(1, factory.getCreatedCount());
        Connection c1 = factory.getConnection();
        Connection c2 = factory.getConnection();
        assertEquals(2, factory.getActiveCount());
        assertEquals(2, factory.getCreatedCount());
        assertNotEquals(c1, c2);
        assertEquals(c1, c1);
        assertTrue(c1.toString().startsWith("PooledConnection"));
        assertNotNull(c1.unwrap(Connection.class));
        c1.setAutoCommit(false); // returned with an open transaction -> rolled back and reset
        c1.close();
        c1.close(); // idempotent
        assertTrue(c1.isClosed());
        assertThrows(SQLException.class, c1::createStatement);
        c2.close();
        assertEquals(0, factory.getActiveCount());
        try (Connection again = factory.getConnection()) {
            assertTrue(again.getAutoCommit());
        }
        assertEquals(2, factory.getCreatedCount(), "no new physical connection needed");
        assertSame(factory.getConfig(), factory.getConfig());
    }

    @Test
    void poolBlocksWhenExhaustedAndFailsAfterClose() throws Exception {
        List<Connection> held = new ArrayList<>();
        for (int i = 0; i < factory.getConfig().poolSize(); i++) {
            held.add(factory.getConnection());
        }
        ExecutorService ex = Executors.newSingleThreadExecutor();
        CountDownLatch started = new CountDownLatch(1);
        Future<Boolean> waiter = ex.submit(() -> {
            started.countDown();
            try (Connection c = factory.getConnection()) {
                return !c.isClosed();
            }
        });
        started.await();
        Thread.sleep(200);
        assertFalse(waiter.isDone(), "caller must wait for a free connection");
        held.remove(0).close();
        assertTrue(waiter.get(5, TimeUnit.SECONDS));
        ex.shutdown();
        for (Connection c : held) {
            c.close();
        }
        factory.close();
        factory.close();
        assertTrue(factory.isClosed());
        assertThrows(DatabaseConnectionException.class, factory::getConnection);
    }

    @Test
    void invalidUrlRaisesConnectionException(@TempDir Path dir) {
        DatabaseConfig bad = DatabaseConfig.sqliteFile(dir.resolve("missing-dir").resolve("x.db"));
        DatabaseConnectionException e = assertThrows(DatabaseConnectionException.class, () -> new PooledConnectionFactory(bad));
        assertTrue(e.isRetryable());
    }

    @Test
    void fileDatabaseUsesWal(@TempDir Path dir) throws SQLException {
        try (PooledConnectionFactory f = new PooledConnectionFactory(DatabaseConfig.sqliteFile(dir.resolve("wal.db")));
             Connection c = f.getConnection(); Statement st = c.createStatement();
             var rs = st.executeQuery("PRAGMA journal_mode")) {
            assertTrue(rs.next());
            assertEquals("wal", rs.getString(1).toLowerCase());
        }
    }

    @Test
    void transactionCommitsAndRollsBack() throws SQLException {
        tx.inTransaction(c -> {
            try (Statement st = c.createStatement()) {
                st.execute("CREATE TABLE t (id INTEGER PRIMARY KEY, v TEXT NOT NULL)");
            }
            return null;
        });
        JdbcHelper jdbc = new JdbcHelper(tx, 5);
        tx.inTransaction(c -> jdbc.update("INSERT INTO t (id, v) VALUES (?, ?)", 1, "a"));
        // failing unit of work: both statements are rolled back
        assertThrows(DataIntegrityException.class, () -> tx.inTransaction("bad insert", c -> {
            jdbc.update("INSERT INTO t (id, v) VALUES (?, ?)", 2, "b");
            return jdbc.update("INSERT INTO t (id, v) VALUES (?, ?)", 1, "dup");
        }));
        assertThrows(IllegalStateException.class, () -> tx.inTransaction(c -> {
            jdbc.update("INSERT INTO t (id, v) VALUES (?, ?)", 3, "c");
            throw new IllegalStateException("boom");
        }));
        assertEquals(List.of(1), tx.withConnection("read", c -> jdbc.query("SELECT id FROM t", rs -> rs.getInt(1))));
        // nested transaction joins the outer one
        tx.inTransaction(c -> tx.inTransaction(inner -> {
            assertSame(c, inner);
            assertTrue(tx.isActive());
            return jdbc.update("INSERT INTO t (id, v) VALUES (?, ?)", 4, "d");
        }));
        assertEquals(2, tx.withConnection("count", c -> tx.withConnection("nested", n -> jdbc.queryOne("SELECT COUNT(*) FROM t", rs -> rs.getInt(1)))).orElseThrow());
        assertEquals(0, jdbc.batch("INSERT INTO t VALUES (?, ?)", List.of(), x -> new Object[0]));
        assertThrows(DataAccessException.class, () -> tx.withConnection("bad sql", c -> jdbc.update("NOT SQL")));
        assertThrows(DataAccessException.class, () -> tx.inTransaction(c -> tx.withConnection("nested bad", n -> jdbc.update("NOT SQL"))));
        assertFalse(tx.isActive());
        assertThrows(IllegalStateException.class, tx::currentConnection);
        assertSame(factory, tx.getConnectionFactory());
        assertTrue(tx.withConnection("null param", c -> jdbc.query("SELECT ? IS NULL", rs -> rs.getBoolean(1), (Object) null)).get(0));
    }

    @Test
    void exceptionTranslation() {
        assertInstanceOf(QueryTimeoutException.class, SqlExceptionTranslator.translate("op", new SQLTimeoutException("t")));
        assertInstanceOf(QueryTimeoutException.class, SqlExceptionTranslator.translate("op", new SQLException("x", null, 5)));
        assertInstanceOf(QueryTimeoutException.class, SqlExceptionTranslator.translate("op", new SQLException("[SQLITE_LOCKED] locked", null, 262)));
        assertInstanceOf(DataIntegrityException.class, SqlExceptionTranslator.translate("op", new SQLIntegrityConstraintViolationException("c")));
        assertInstanceOf(DataIntegrityException.class, SqlExceptionTranslator.translate("op", new SQLException("c", "23505", 0)));
        assertInstanceOf(DataIntegrityException.class, SqlExceptionTranslator.translate("op", new SQLException("c", null, 1555)));
        assertInstanceOf(DatabaseConnectionException.class, SqlExceptionTranslator.translate("op", new SQLNonTransientConnectionException("n")));
        assertInstanceOf(DatabaseConnectionException.class, SqlExceptionTranslator.translate("op", new SQLException("n", "08001", 0)));
        assertInstanceOf(DatabaseConnectionException.class, SqlExceptionTranslator.translate("op", new SQLException("n", null, 14)));
        DataAccessException generic = SqlExceptionTranslator.translate("op", new SQLException("weird", "HY000", 1));
        assertEquals(DataAccessException.class, generic.getClass());
        assertEquals("HY000", generic.getSqlState());
        assertEquals(1, generic.getVendorCode());
        assertFalse(generic.isRetryable());
        assertTrue(new QueryTimeoutException("q", null).isRetryable());
        DataAccessException plain = new DataAccessException("plain");
        assertNull(plain.getSqlState());
        assertEquals(0, plain.getVendorCode());
        assertEquals("x", new DataAccessException("x", null).getMessage());
        assertInstanceOf(DataAccessException.class, SqlExceptionTranslator.translate("op", new SQLException()));
    }
}
