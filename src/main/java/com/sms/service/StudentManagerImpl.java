package com.sms.service;

import com.sms.domain.Course;
import com.sms.domain.Student;
import com.sms.domain.StudentPatch;
import com.sms.domain.StudentSortField;
import com.sms.domain.StudentValidator;
import com.sms.exception.DataAccessException;
import com.sms.exception.DatabaseConnectionException;
import com.sms.exception.DuplicateStudentException;
import com.sms.exception.InvalidStudentIdException;
import com.sms.exception.StaleStudentException;
import com.sms.exception.StudentNotFoundException;
import com.sms.repository.ConnectionFactory;
import com.sms.repository.CourseRepository;
import com.sms.repository.DatabaseConfig;
import com.sms.repository.DatabaseVendor;
import com.sms.repository.GradeStats;
import com.sms.repository.HistoryEntry;
import com.sms.repository.JdbcCourseRepository;
import com.sms.repository.JdbcHelper;
import com.sms.repository.JdbcStudentRepository;
import com.sms.repository.PooledConnectionFactory;
import com.sms.repository.SchemaMigrator;
import com.sms.repository.SqlWork;
import com.sms.repository.StudentRepository;
import com.sms.repository.TransactionManager;
import com.sms.util.FuzzyMatcher;
import com.sms.util.Statistics;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * JDBC/SQLite implementation of {@link StudentManager}.
 *
 * <h2>Design</h2>
 * <ul>
 *     <li><b>Singleton</b> - one instance per process, created lazily with double-checked locking on a
 *     {@code volatile} field ({@link #getInstance()}), or explicitly with {@link #initialize(DatabaseConfig)}
 *     (used by the tests to point at an in-memory database).</li>
 *     <li><b>Transactions</b> - every write runs in {@link TransactionManager#inTransaction}: commit on
 *     success, rollback on any exception.</li>
 *     <li><b>Concurrency</b> - a fair {@link ReentrantReadWriteLock}: many concurrent readers (table refresh,
 *     search, statistics), exclusive writers. Combined with the connection pool this keeps the GUI's
 *     background refresh and user actions from interfering.</li>
 *     <li><b>Retry</b> - transient database errors (busy/locked) are retried by a {@link RetryPolicy}.</li>
 *     <li><b>Observer</b> - registered {@link StudentEventListener}s are notified after each commit.</li>
 *     <li><b>Logging</b> - every operation, error and its duration is logged with java.util.logging.</li>
 *     <li><b>Schema</b> - pending migrations are applied at start-up ({@link SchemaMigrator}).</li>
 *     <li><b>Shutdown hook</b> - closes the connection pool gracefully when the JVM exits.</li>
 * </ul>
 */
public final class StudentManagerImpl implements StudentManager {

    /** Logger of this class. */
    private static final Logger LOG = Logger.getLogger(StudentManagerImpl.class.getName());

    /** System property that overrides the database file location. */
    public static final String DB_PATH_PROPERTY = "sms.db.path";
    /** Default database file, relative to the working directory. */
    public static final String DEFAULT_DB_PATH = "data/students.db";

    /** The singleton instance ({@code volatile} for double-checked locking). */
    private static volatile StudentManagerImpl instance;
    /** Ensures the shutdown hook is registered only once. */
    private static final AtomicBoolean SHUTDOWN_HOOK_REGISTERED = new AtomicBoolean();

    /** Connection pool. */
    private final ConnectionFactory connectionFactory;
    /** Provides the connection of the current unit of work. */
    private final TransactionManager tx;
    /** Student persistence. */
    private final StudentRepository students;
    /** Course repository (unknown course codes are created on the fly). */
    private final CourseRepository courses;
    /** Applies schema migrations. */
    private final SchemaMigrator migrator;
    /** Retries transient database errors. */
    private final RetryPolicy retryPolicy;
    /** Many readers or one writer. */
    private final ReadWriteLock lock = new ReentrantReadWriteLock(true);
    /** Registered observers. */
    private final List<StudentEventListener> listeners = new CopyOnWriteArrayList<>();
    /** Whether the pool/manager has been closed. */
    private final AtomicBoolean closed = new AtomicBoolean();

    // ================================================================== construction / singleton

    /**
     * Creates the manager and migrates the schema.
     *
     * @param connectionFactory source of connections
     * @param retryPolicy       retry policy for transient errors
     */
    private StudentManagerImpl(ConnectionFactory connectionFactory, RetryPolicy retryPolicy) {
        this.connectionFactory = connectionFactory;
        this.retryPolicy = retryPolicy;
        this.tx = new TransactionManager(connectionFactory);
        JdbcHelper jdbc = new JdbcHelper(tx, connectionFactory.getConfig().queryTimeoutSeconds());
        this.courses = new JdbcCourseRepository(jdbc);
        this.students = new JdbcStudentRepository(jdbc, courses);
        this.migrator = new SchemaMigrator(tx, connectionFactory.getConfig().vendor());
        int applied = migrator.migrate();
        LOG.info(() -> "StudentManager ready (schema version " + migrator.currentVersion()
                + (applied > 0 ? ", " + applied + " migration(s) applied" : "") + ")");
    }

    /**
     * Returns the singleton, creating it on first use with the default database file
     * ({@value #DEFAULT_DB_PATH} or the {@value #DB_PATH_PROPERTY} system property).
     *
     * @return the shared instance
     * @throws DataAccessException if the database cannot be opened or migrated
     */
    public static StudentManagerImpl getInstance() {
        StudentManagerImpl local = instance;
        if (local == null) {
            synchronized (StudentManagerImpl.class) {
                local = instance;
                if (local == null) {
                    local = create(defaultConfig());
                    instance = local;
                }
            }
        }
        return local;
    }

    /**
     * Creates the singleton for a specific database. Must be called before {@link #getInstance()}.
     *
     * @param config database settings
     * @return the new instance
     * @throws IllegalStateException if an instance already exists (call {@link #shutdownInstance()} first)
     */
    public static synchronized StudentManagerImpl initialize(DatabaseConfig config) {
        if (instance != null) {
            throw new IllegalStateException("StudentManager is already initialised; call shutdownInstance() first");
        }
        instance = create(config);
        return instance;
    }

    /**
     * Closes and discards the singleton (no-op if none exists). Used by the shutdown hook and tests.
     */
    public static synchronized void shutdownInstance() {
        if (instance != null) {
            instance.shutdown();
            instance = null;
        }
    }

    /**
     * Tells whether the singleton has been created.
     *
     * @return {@code true} if an instance exists
     */
    public static boolean isInitialized() {
        return instance != null;
    }

    /**
     * Creates the pool and the manager; closes the pool if start-up fails.
     *
     * @param config database settings
     * @return the manager
     */
    private static StudentManagerImpl create(DatabaseConfig config) {
        ConnectionFactory factory = new PooledConnectionFactory(config);
        try {
            StudentManagerImpl manager = new StudentManagerImpl(factory, RetryPolicy.DEFAULT);
            registerShutdownHook();
            return manager;
        } catch (RuntimeException e) {
            factory.close();
            throw e;
        }
    }

    /**
     * Configuration for the default database file (creating its folder).
     *
     * @return the configuration
     */
    private static DatabaseConfig defaultConfig() {
        Path file = Path.of(System.getProperty(DB_PATH_PROPERTY, DEFAULT_DB_PATH));
        try {
            if (file.toAbsolutePath().getParent() != null) {
                Files.createDirectories(file.toAbsolutePath().getParent());
            }
        } catch (IOException e) {
            throw new DataAccessException("Cannot create database directory for " + file + ": " + e.getMessage());
        }
        return DatabaseConfig.sqliteFile(file);
    }

    /** Registers (once) a JVM shutdown hook that closes the database. */
    private static void registerShutdownHook() {
        if (SHUTDOWN_HOOK_REGISTERED.compareAndSet(false, true)) {
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                LOG.info("JVM shutting down - closing database");
                shutdownInstance();
            }, "sms-shutdown-hook"));
        }
    }

    /**
     * Closes the connection pool. Subsequent calls on this instance fail with
     * {@link DatabaseConnectionException}.
     */
    public void shutdown() {
        if (closed.compareAndSet(false, true)) {
            Lock w = lock.writeLock();
            w.lock(); // wait for running operations
            try {
                connectionFactory.close();
            } finally {
                w.unlock();
            }
            listeners.clear();
            LOG.info("StudentManager shut down");
        }
    }

    /**
     * Returns the applied schema version.
     *
     * @return version number
     */
    public int getSchemaVersion() {
        return read("Read schema version", c -> migrator.currentVersion());
    }

    /**
     * Returns the database configuration in use.
     *
     * @return configuration
     */
    public DatabaseConfig getDatabaseConfig() {
        return connectionFactory.getConfig();
    }

    // ================================================================== locking + transaction helpers

    /**
     * Runs read-only work under the read lock, with retry.
     *
     * @param operation description
     * @param work      the work
     * @param <T>       result type
     * @return the result
     */
    private <T> T read(String operation, SqlWork<T> work) {
        ensureOpen();
        Lock r = lock.readLock();
        r.lock();
        try {
            return retryPolicy.execute(operation, () -> tx.withConnection(operation, work));
        } finally {
            r.unlock();
        }
    }

    /**
     * Runs work in a transaction under the write lock, with retry and logging.
     *
     * @param operation description
     * @param work      the work
     * @param <T>       result type
     * @return the result
     */
    private <T> T write(String operation, SqlWork<T> work) {
        ensureOpen();
        Lock w = lock.writeLock();
        w.lock();
        long start = System.nanoTime();
        try {
            T result = retryPolicy.execute(operation, () -> tx.inTransaction(operation, work));
            LOG.fine(() -> operation + " committed in " + (System.nanoTime() - start) / 1_000_000 + " ms");
            return result;
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, operation + " failed: " + e.getMessage());
            throw e;
        } finally {
            w.unlock();
        }
    }

    /**
     * Fails if the manager was shut down.
     *
     * @throws DatabaseConnectionException if closed
     */
    private void ensureOpen() {
        if (closed.get()) {
            throw new DatabaseConnectionException("StudentManager has been shut down", null);
        }
    }

    /**
     * Notifies all listeners; a failing listener is logged and skipped.
     *
     * @param event the event
     */
    private void fire(StudentEvent event) {
        for (StudentEventListener l : listeners) {
            try {
                l.onStudentEvent(event);
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "Listener " + l + " failed on " + event, e);
            }
        }
    }

    // ================================================================== create / update / delete

    @Override
    public void addStudent(Student student) {
        Objects.requireNonNull(student, "student");
        write("Add student " + student.getStudentID(), c -> {
            if (students.existsById(student.getStudentID())) {
                throw new DuplicateStudentException(student.getStudentID());
            }
            students.insert(student);
            return null;
        });
        LOG.info(() -> "Added " + student);
        fire(StudentEvent.of(StudentEvent.Type.ADDED, student.getStudentID()));
    }

    @Override
    public void addStudents(List<Student> batch) {
        Objects.requireNonNull(batch, "students");
        if (batch.isEmpty()) {
            return;
        }
        Set<String> ids = new HashSet<>();
        for (Student s : batch) {
            if (!ids.add(s.getStudentID())) {
                throw new DuplicateStudentException(s.getStudentID());
            }
        }
        write("Batch insert of " + batch.size() + " students", c -> {
            for (Student s : batch) {
                if (students.existsById(s.getStudentID())) {
                    throw new DuplicateStudentException(s.getStudentID());
                }
            }
            students.insertAll(batch);
            return null;
        });
        LOG.info(() -> "Batch-added " + batch.size() + " students");
        fire(StudentEvent.bulk(StudentEvent.Type.IMPORTED, batch.size()));
    }

    @Override
    public void removeStudent(String studentID) {
        String id = StudentValidator.validateStudentId(studentID);
        write("Remove student " + id, c -> {
            if (!students.deleteById(id)) {
                throw new StudentNotFoundException(id);
            }
            return null;
        });
        LOG.info(() -> "Removed student " + id);
        fire(StudentEvent.of(StudentEvent.Type.REMOVED, id));
    }

    @Override
    public void updateStudent(String studentID, Student updatedStudent) {
        Objects.requireNonNull(updatedStudent, "updatedStudent");
        String id = StudentValidator.validateStudentId(studentID);
        if (!id.equals(updatedStudent.getStudentID())) {
            throw new InvalidStudentIdException("The student ID cannot be changed (" + id + " -> "
                    + updatedStudent.getStudentID() + ")");
        }
        Student toStore = updatedStudent.copy();
        write("Update student " + id, c -> {
            OptionalInt stored = students.findVersion(id);
            if (stored.isEmpty()) {
                throw new StudentNotFoundException(id);
            }
            if (toStore.getVersion() > 0) {
                if (!students.updateIfVersion(toStore, toStore.getVersion())) {
                    throw new StaleStudentException(id, toStore.getVersion(), stored.getAsInt());
                }
            } else {
                students.update(toStore);
            }
            return null;
        });
        updatedStudent.setVersion(toStore.getVersion());
        LOG.info(() -> "Updated " + toStore + " (now version " + toStore.getVersion() + ")");
        fire(StudentEvent.of(StudentEvent.Type.UPDATED, id));
    }

    @Override
    public Student patchStudent(String studentID, StudentPatch patch) {
        Objects.requireNonNull(patch, "patch");
        String id = StudentValidator.validateStudentId(studentID);
        Student result = write("Patch student " + id, c -> {
            Student current = students.findById(id).orElseThrow(() -> new StudentNotFoundException(id));
            if (patch.isEmpty()) {
                return current;
            }
            Student patched = patch.applyTo(current);
            students.updateIfVersion(patched, current.getVersion());
            return patched;
        });
        if (!patch.isEmpty()) {
            LOG.info(() -> "Patched " + result);
            fire(StudentEvent.of(StudentEvent.Type.UPDATED, id));
        }
        return result.copy();
    }

    // ================================================================== queries

    @Override
    public Optional<Student> findStudent(String studentID) {
        if (!StudentValidator.isValidStudentId(studentID)) {
            return Optional.empty();
        }
        String id = StudentValidator.validateStudentId(studentID);
        return read("Find student " + id, c -> students.findById(id));
    }

    @Override
    public ArrayList<Student> displayAllStudents(StudentSortField sortField, boolean ascending) {
        Objects.requireNonNull(sortField, "sortField");
        return new ArrayList<>(read("List students", c -> students.findAll(sortField, ascending)));
    }

    @Override
    public Page<Student> getPage(int pageIndex, int pageSize, StudentSortField sortField, boolean ascending) {
        if (pageIndex < 0 || pageSize < 1) {
            throw new IllegalArgumentException("pageIndex must be >= 0 and pageSize >= 1");
        }
        return read("Load page " + pageIndex, c -> {
            long total = students.count();
            int lastPage = (int) Math.max(0, (total - 1) / pageSize);
            int page = Math.min(pageIndex, lastPage);
            List<Student> items = students.findPage(page * pageSize, pageSize, sortField, ascending);
            return new Page<>(items, page, pageSize, total);
        });
    }

    @Override
    public long countStudents() {
        return read("Count students", c -> students.count());
    }

    @Override
    public ArrayList<Student> searchStudents(String query) {
        if (query == null || query.isBlank()) {
            return displayAllStudents();
        }
        String q = query.trim();
        List<Student> result = read("Search '" + q + "'", c -> {
            List<Student> like = students.searchLike(q);
            if (FuzzyMatcher.allowedDistance(q.length()) == 0) {
                return like;
            }
            Set<String> found = like.stream().map(Student::getStudentID).collect(Collectors.toSet());
            List<Student> fuzzy = students.findAll().stream()
                    .filter(s -> !found.contains(s.getStudentID()))
                    .filter(s -> FuzzyMatcher.matches(q, s.getName()))
                    .sorted(Comparator.comparingDouble((Student s) -> FuzzyMatcher.similarity(q, s.getName())).reversed()
                            .thenComparing(Student::getName))
                    .toList();
            List<Student> all = new ArrayList<>(like);
            all.addAll(fuzzy);
            return all;
        });
        LOG.fine(() -> "Search '" + q + "' returned " + result.size() + " result(s)");
        return new ArrayList<>(result);
    }

    // ================================================================== statistics

    @Override
    public double calculateAverageGrade(Predicate<Student> filter) {
        Objects.requireNonNull(filter, "filter");
        List<Double> grades = displayAllStudents(StudentSortField.ID, true).stream()
                .filter(filter)
                .map(Student::getGrade)
                .toList();
        List<Double> filtered = Statistics.withoutOutliers(grades);
        if (filtered.size() < grades.size()) {
            LOG.fine(() -> "Average: ignored " + (grades.size() - filtered.size()) + " outlier grade(s)");
        }
        return Statistics.round2(filtered.stream().mapToDouble(Double::doubleValue).average().orElse(0.0));
    }

    @Override
    public double getCachedAverageGrade() {
        GradeStats stats = read("Read grade cache", c -> students.readGradeStats());
        return Double.isNaN(stats.averageGrade()) ? 0.0 : Statistics.round2(stats.averageGrade());
    }

    @Override
    public GradeStatistics getStatistics(Predicate<Student> filter) {
        Objects.requireNonNull(filter, "filter");
        return StudentAnalytics.summarize(displayAllStudents().stream().filter(filter).toList());
    }

    @Override
    public double calculateGPA(String studentID) {
        String id = StudentValidator.validateStudentId(studentID);
        return read("GPA of " + id, c -> {
            Student s = students.findById(id).orElseThrow(() -> new StudentNotFoundException(id));
            return s.calculateGPA(courses.creditsByCourse());
        });
    }

    // ================================================================== CSV

    @Override
    public int exportStudents(Path file) {
        Objects.requireNonNull(file, "file");
        List<Student> all = displayAllStudents();
        StudentCsvMapper.write(file, all);
        LOG.info(() -> "Exported " + all.size() + " students to " + file.toAbsolutePath());
        return all.size();
    }

    @Override
    public ImportResult importStudents(Path file, ConflictStrategy strategy) {
        Objects.requireNonNull(file, "file");
        Objects.requireNonNull(strategy, "strategy");
        StudentCsvMapper.ParsedFile parsed = StudentCsvMapper.read(file);
        ImportResult result = write("Import " + file.getFileName(), c -> {
            // created inside the unit of work so that a retried attempt starts from a clean state
            List<ImportResult.RowError> errors = new ArrayList<>(parsed.errors());
            List<Student> toInsert = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            int updated = 0;
            int skipped = parsed.errors().size();
            for (StudentCsvMapper.ParsedRow row : parsed.rows()) {
                Student s = row.student();
                if (!seen.add(s.getStudentID())) {
                    errors.add(new ImportResult.RowError(row.lineNumber(), "Duplicate ID " + s.getStudentID() + " in file"));
                    skipped++;
                    continue;
                }
                if (students.existsById(s.getStudentID())) {
                    switch (strategy) {
                        case SKIP -> {
                            errors.add(new ImportResult.RowError(row.lineNumber(),
                                    "Student " + s.getStudentID() + " already exists - skipped"));
                            skipped++;
                        }
                        case OVERWRITE -> {
                            students.update(s);
                            updated++;
                        }
                        case FAIL -> throw new DuplicateStudentException(s.getStudentID());
                        default -> throw new IllegalStateException("Unknown strategy " + strategy);
                    }
                } else {
                    toInsert.add(s);
                }
            }
            students.insertAll(toInsert);
            return new ImportResult(toInsert.size(), updated, skipped, errors);
        });

        LOG.info(() -> "Import of " + file.toAbsolutePath() + ": " + result.summary());
        result.errors().forEach(e -> LOG.warning(() -> "Import: " + e));
        if (result.totalImported() > 0) {
            fire(StudentEvent.bulk(StudentEvent.Type.IMPORTED, result.totalImported()));
        }
        return result;
    }

    // ================================================================== courses

    @Override
    public List<Course> getAllCourses() {
        return read("List courses", c -> courses.findAll());
    }

    @Override
    public void saveCourse(Course course) {
        Objects.requireNonNull(course, "course");
        write("Save course " + course.courseCode(), c -> {
            if (!courses.update(course)) {
                courses.insert(course);
            }
            return null;
        });
        LOG.info(() -> "Saved course " + course.displayLabel());
        fire(StudentEvent.bulk(StudentEvent.Type.COURSES_CHANGED, 1));
    }

    @Override
    public boolean removeCourse(String courseCode) {
        String code = StudentValidator.validateCourseCode(courseCode);
        boolean removed = write("Remove course " + code, c -> courses.deleteById(code));
        if (removed) {
            LOG.info(() -> "Removed course " + code + " (enrollments cascaded)");
            fire(StudentEvent.bulk(StudentEvent.Type.COURSES_CHANGED, 1));
        }
        return removed;
    }

    // ================================================================== history / backup

    @Override
    public List<HistoryEntry> getHistory(String studentID) {
        String id = StudentValidator.validateStudentId(studentID);
        return read("History of " + id, c -> students.findHistory(id));
    }

    @Override
    public void backupDatabase(Path target) {
        Objects.requireNonNull(target, "target");
        if (connectionFactory.getConfig().vendor() != DatabaseVendor.SQLITE) {
            throw new UnsupportedOperationException("Online backup is implemented for SQLite only");
        }
        Path absolute = target.toAbsolutePath();
        try {
            if (absolute.getParent() != null) {
                Files.createDirectories(absolute.getParent());
            }
            Files.deleteIfExists(absolute);
        } catch (IOException e) {
            throw new DataAccessException("Cannot prepare backup file " + absolute + ": " + e.getMessage());
        }
        read("Backup database", c -> {
            // VACUUM INTO writes a consistent, compacted snapshot without blocking readers.
            try (PreparedStatement ps = c.prepareStatement("VACUUM INTO ?")) {
                ps.setString(1, absolute.toString());
                ps.execute();
            }
            return null;
        });
        LOG.info(() -> "Database backed up to " + absolute);
    }

    // ================================================================== observers

    @Override
    public void addStudentListener(StudentEventListener listener) {
        listeners.add(Objects.requireNonNull(listener, "listener"));
    }

    @Override
    public void removeStudentListener(StudentEventListener listener) {
        listeners.remove(listener);
    }
}
