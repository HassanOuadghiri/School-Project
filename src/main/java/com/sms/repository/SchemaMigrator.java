package com.sms.repository;

import com.sms.exception.DataAccessException;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Versioned schema migrations (a minimal Flyway).
 *
 * <p>Scripts live on the classpath in {@code db/migration/<vendor>/} and are listed, in order, in
 * that folder's {@code migrations.txt}. File names follow {@code V<number>__<description>.sql}.
 * The table {@code schema_version} records every applied script. Each script runs in its own
 * transaction, so a failing migration leaves the database at the previous version - existing data
 * is never dropped (new columns are added with {@code ALTER TABLE ... ADD COLUMN}).</p>
 */
public class SchemaMigrator {

    /** Logger of this class. */
    private static final Logger LOG = Logger.getLogger(SchemaMigrator.class.getName());
    /** Migration file name pattern {@code V<n>__<description>.sql}. */
    private static final Pattern FILE_PATTERN = Pattern.compile("^V(\\d+)__(.+)\\.sql$");

    /** Provides the connection of the current unit of work. */
    private final TransactionManager tx;
    /** Classpath folder of the vendor's scripts. */
    private final String migrationPath;

    /**
     * A migration script.
     *
     * @param version     version number
     * @param description description derived from the file name
     * @param resource    classpath resource
     */
    public record Migration(int version, String description, String resource) {
    }

    /**
     * Creates a migrator.
     *
     * @param tx     transaction manager
     * @param vendor database vendor (selects the script folder)
     */
    public SchemaMigrator(TransactionManager tx, DatabaseVendor vendor) {
        this.tx = Objects.requireNonNull(tx);
        this.migrationPath = vendor.migrationPath();
    }

    /**
     * Applies all pending migrations.
     *
     * @return number of migrations applied
     * @throws DataAccessException if a script cannot be read or fails
     */
    public int migrate() {
        tx.inTransaction("Create schema_version table", c -> {
            try (Statement st = c.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS schema_version ("
                        + "version INTEGER PRIMARY KEY, description TEXT NOT NULL, "
                        + "appliedAt TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)");
            }
            return null;
        });
        int current = currentVersion();
        int applied = 0;
        for (Migration m : availableMigrations()) {
            if (m.version() <= current) {
                continue;
            }
            List<String> statements = SqlScriptParser.split(readResource(m.resource()));
            tx.inTransaction("Migration V" + m.version(), c -> {
                try (Statement st = c.createStatement()) {
                    for (String sql : statements) {
                        st.execute(sql);
                    }
                }
                new JdbcHelper(tx, 60).update(
                        "INSERT INTO schema_version (version, description) VALUES (?, ?)", m.version(), m.description());
                return null;
            });
            LOG.info(() -> "Applied migration V" + m.version() + " - " + m.description());
            applied++;
        }
        return applied;
    }

    /**
     * Returns the highest applied version.
     *
     * @return version number, 0 if none applied
     */
    public int currentVersion() {
        return tx.withConnection("Read schema version", c -> {
            try (Statement st = c.createStatement();
                 var rs = st.executeQuery("SELECT COALESCE(MAX(version), 0) FROM schema_version")) {
                return rs.next() ? rs.getInt(1) : 0;
            } catch (SQLException e) {
                if (String.valueOf(e.getMessage()).contains("no such table")) {
                    return 0;
                }
                throw e;
            }
        });
    }

    /**
     * Lists the migrations found on the classpath, ordered by version.
     *
     * @return migrations
     * @throws DataAccessException if the index file is missing or malformed
     */
    public List<Migration> availableMigrations() {
        String index = readResource(migrationPath + "/migrations.txt");
        List<Migration> list = new ArrayList<>();
        for (String line : index.split("\\R")) {
            String name = line.trim();
            if (name.isEmpty() || name.startsWith("#")) {
                continue;
            }
            Matcher m = FILE_PATTERN.matcher(name);
            if (!m.matches()) {
                throw new DataAccessException("Invalid migration file name: " + name);
            }
            list.add(new Migration(Integer.parseInt(m.group(1)), m.group(2).replace('_', ' '),
                    migrationPath + "/" + name));
        }
        list.sort((a, b) -> Integer.compare(a.version(), b.version()));
        return list;
    }

    /**
     * Reads a UTF-8 classpath resource.
     *
     * @param resource resource path
     * @return the content
     */
    private static String readResource(String resource) {
        InputStream in = SchemaMigrator.class.getClassLoader().getResourceAsStream(resource);
        if (in == null) {
            throw new DataAccessException("Migration resource not found: " + resource);
        }
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            return r.lines().collect(Collectors.joining("\n"));
        } catch (IOException e) {
            throw new DataAccessException("Cannot read " + resource + ": " + e.getMessage());
        }
    }
}
