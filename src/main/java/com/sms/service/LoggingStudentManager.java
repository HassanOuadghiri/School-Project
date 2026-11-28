package com.sms.service;

import com.sms.domain.Course;
import com.sms.domain.Student;
import com.sms.domain.StudentPatch;
import com.sms.domain.StudentSortField;
import com.sms.repository.HistoryEntry;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Decorator that logs every call with its duration and collects performance metrics
 * (call count, failures, average and maximum time per operation).
 */
public class LoggingStudentManager extends StudentManagerDecorator {

    /** Logger of this class. */
    private static final Logger LOG = Logger.getLogger(LoggingStudentManager.class.getName());

    /** Calls slower than this are logged as warnings. */
    public static final long SLOW_CALL_MILLIS = 500;

    /** Metrics per operation name. */
    private final Map<String, OperationStats> metrics = new ConcurrentHashMap<>();

    /**
     * Immutable view of the metrics of one operation.
     *
     * @param calls      number of calls
     * @param failures   number of calls that threw
     * @param avgMillis  average duration in milliseconds
     * @param maxMillis  longest duration in milliseconds
     */
    public record Metric(long calls, long failures, double avgMillis, double maxMillis) {
    }

    /** Thread-safe accumulator. */
    private static final class OperationStats {
        /** Creates empty statistics. */
        OperationStats() {
        }

        /** Number of calls. */
        private final LongAdder calls = new LongAdder();
        /** Number of calls that threw. */
        private final LongAdder failures = new LongAdder();
        /** Sum of all call durations in nanoseconds. */
        private final LongAdder totalNanos = new LongAdder();
        /** Longest call in nanoseconds. */
        private final AtomicLong maxNanos = new AtomicLong();

        /**
         * Records one call.
         *
         * @param nanos  duration in nanoseconds
         * @param failed whether the call threw
         */
        void record(long nanos, boolean failed) {
            calls.increment();
            totalNanos.add(nanos);
            maxNanos.accumulateAndGet(nanos, Math::max);
            if (failed) {
                failures.increment();
            }
        }

        /**
         * Creates an immutable snapshot.
         *
         * @return the current metric values
         */
        Metric snapshot() {
            long n = calls.sum();
            return new Metric(n, failures.sum(), n == 0 ? 0 : totalNanos.sum() / 1e6 / n, maxNanos.get() / 1e6);
        }
    }

    /**
     * Wraps a manager.
     *
     * @param delegate the manager to decorate
     */
    public LoggingStudentManager(StudentManager delegate) {
        super(delegate);
    }

    /**
     * Runs a call, measuring and logging its duration and failures.
     *
     * @param operation operation name
     * @param call      the call
     * @param <T>       result type
     * @return the call's result
     */
    private <T> T timed(String operation, Supplier<T> call) {
        long start = System.nanoTime();
        boolean failed = false;
        try {
            return call.get();
        } catch (RuntimeException e) {
            failed = true;
            LOG.log(Level.WARNING, () -> operation + " threw " + e.getClass().getSimpleName() + ": " + e.getMessage());
            throw e;
        } finally {
            long nanos = System.nanoTime() - start;
            metrics.computeIfAbsent(operation, k -> new OperationStats()).record(nanos, failed);
            long ms = nanos / 1_000_000;
            if (ms >= SLOW_CALL_MILLIS) {
                LOG.warning(() -> "Slow operation " + operation + ": " + ms + " ms");
            } else {
                LOG.fine(() -> operation + " took " + ms + " ms");
            }
        }
    }

    /**
     * Variant of {@link #timed} for calls without result.
     *
     * @param operation operation name
     * @param call      the call
     */
    private void timedVoid(String operation, Runnable call) {
        timed(operation, () -> {
            call.run();
            return null;
        });
    }

    /**
     * Returns a snapshot of all metrics, sorted by operation name.
     *
     * @return operation → metric
     */
    public Map<String, Metric> getMetrics() {
        Map<String, Metric> snapshot = new TreeMap<>();
        metrics.forEach((k, v) -> snapshot.put(k, v.snapshot()));
        return snapshot;
    }

    /**
     * Formats the metrics as a small text table.
     *
     * @return report text
     */
    public String metricsReport() {
        StringBuilder sb = new StringBuilder(String.format("%-24s %7s %8s %10s %10s%n", "operation", "calls", "failed", "avg ms", "max ms"));
        getMetrics().forEach((op, m) -> sb.append(String.format(java.util.Locale.ROOT, "%-24s %7d %8d %10.2f %10.2f%n",
                op, m.calls(), m.failures(), m.avgMillis(), m.maxMillis())));
        return sb.toString();
    }

    @Override
    public void addStudent(Student student) {
        timedVoid("addStudent", () -> super.addStudent(student));
    }

    @Override
    public void addStudents(List<Student> students) {
        timedVoid("addStudents", () -> super.addStudents(students));
    }

    @Override
    public void removeStudent(String studentID) {
        timedVoid("removeStudent", () -> super.removeStudent(studentID));
    }

    @Override
    public void updateStudent(String studentID, Student updatedStudent) {
        timedVoid("updateStudent", () -> super.updateStudent(studentID, updatedStudent));
    }

    @Override
    public Student patchStudent(String studentID, StudentPatch patch) {
        return timed("patchStudent", () -> super.patchStudent(studentID, patch));
    }

    @Override
    public Optional<Student> findStudent(String studentID) {
        return timed("findStudent", () -> super.findStudent(studentID));
    }

    @Override
    public ArrayList<Student> displayAllStudents(StudentSortField sortField, boolean ascending) {
        return timed("displayAllStudents", () -> super.displayAllStudents(sortField, ascending));
    }

    @Override
    public Page<Student> getPage(int pageIndex, int pageSize, StudentSortField sortField, boolean ascending) {
        return timed("getPage", () -> super.getPage(pageIndex, pageSize, sortField, ascending));
    }

    @Override
    public long countStudents() {
        return timed("countStudents", super::countStudents);
    }

    @Override
    public ArrayList<Student> searchStudents(String query) {
        return timed("searchStudents", () -> super.searchStudents(query));
    }

    @Override
    public double calculateAverageGrade(Predicate<Student> filter) {
        return timed("calculateAverageGrade", () -> super.calculateAverageGrade(filter));
    }

    @Override
    public double getCachedAverageGrade() {
        return timed("getCachedAverageGrade", super::getCachedAverageGrade);
    }

    @Override
    public GradeStatistics getStatistics(Predicate<Student> filter) {
        return timed("getStatistics", () -> super.getStatistics(filter));
    }

    @Override
    public double calculateGPA(String studentID) {
        return timed("calculateGPA", () -> super.calculateGPA(studentID));
    }

    @Override
    public int exportStudents(Path file) {
        return timed("exportStudents", () -> super.exportStudents(file));
    }

    @Override
    public ImportResult importStudents(Path file, ConflictStrategy strategy) {
        return timed("importStudents", () -> super.importStudents(file, strategy));
    }

    @Override
    public List<Course> getAllCourses() {
        return timed("getAllCourses", super::getAllCourses);
    }

    @Override
    public void saveCourse(Course course) {
        timedVoid("saveCourse", () -> super.saveCourse(course));
    }

    @Override
    public boolean removeCourse(String courseCode) {
        return timed("removeCourse", () -> super.removeCourse(courseCode));
    }

    @Override
    public List<HistoryEntry> getHistory(String studentID) {
        return timed("getHistory", () -> super.getHistory(studentID));
    }

    @Override
    public void backupDatabase(Path target) {
        timedVoid("backupDatabase", () -> super.backupDatabase(target));
    }
}
