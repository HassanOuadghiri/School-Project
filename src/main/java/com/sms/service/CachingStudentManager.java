package com.sms.service;

import com.sms.domain.Course;
import com.sms.domain.Student;
import com.sms.domain.StudentPatch;
import com.sms.domain.StudentSortField;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Decorator that caches the most frequent read operations (full student lists per sort order,
 * student count and course list). The cache is invalidated
 * <ul>
 *     <li>by every write made through this decorator, and</li>
 *     <li>by change events from the wrapped manager (Observer), so writes made through another path
 *     are noticed as well.</li>
 * </ul>
 * Cached lists are deep-copied on every hit so callers can never corrupt the cache.
 */
public class CachingStudentManager extends StudentManagerDecorator {

    /** Logger of this class. */
    private static final Logger LOG = Logger.getLogger(CachingStudentManager.class.getName());

    /** Cached values by key (e.g. {@code all:NAME:true}, {@code count}). */
    private final Map<String, Object> cache = new ConcurrentHashMap<>();
    /** Number of reads answered from the cache. */
    private final AtomicLong hits = new AtomicLong();
    /** Number of reads that had to go to the delegate. */
    private final AtomicLong misses = new AtomicLong();
    /** Observer registered on the delegate; clears the cache on every change. */
    private final StudentEventListener invalidator = event -> invalidate();

    /**
     * Wraps a manager and subscribes to its change events.
     *
     * @param delegate the manager to decorate
     */
    public CachingStudentManager(StudentManager delegate) {
        super(delegate);
        delegate.addStudentListener(invalidator);
    }

    /**
     * Drops every cached entry.
     */
    public void invalidate() {
        if (!cache.isEmpty()) {
            cache.clear();
            LOG.fine("Cache invalidated");
        }
    }

    /**
     * Number of cache hits so far.
     *
     * @return hit count
     */
    public long getHitCount() {
        return hits.get();
    }

    /**
     * Number of cache misses so far.
     *
     * @return miss count
     */
    public long getMissCount() {
        return misses.get();
    }

    /**
     * Returns the cached value for a key, loading and storing it on a miss.
     *
     * @param key    cache key
     * @param loader loads the value on a miss
     * @param <T>    value type
     * @return the cached or freshly loaded value
     */
    @SuppressWarnings("unchecked")
    private <T> T cached(String key, Supplier<T> loader) {
        Object value = cache.get(key);
        if (value != null) {
            hits.incrementAndGet();
            return (T) value;
        }
        misses.incrementAndGet();
        T loaded = loader.get();
        cache.put(key, loaded);
        return loaded;
    }

    /**
     * Copies every student so callers cannot modify cached instances.
     *
     * @param list cached list
     * @return independent copies
     */
    private static ArrayList<Student> deepCopy(List<Student> list) {
        ArrayList<Student> copy = new ArrayList<>(list.size());
        list.forEach(s -> copy.add(s.copy()));
        return copy;
    }

    // ------------------------------------------------------------------ cached reads

    @Override
    public ArrayList<Student> displayAllStudents(StudentSortField sortField, boolean ascending) {
        List<Student> list = cached("all:" + sortField + ":" + ascending,
                () -> List.copyOf(super.displayAllStudents(sortField, ascending)));
        return deepCopy(list);
    }

    @Override
    public long countStudents() {
        return cached("count", super::countStudents);
    }

    @Override
    public List<Course> getAllCourses() {
        return cached("courses", () -> List.copyOf(super.getAllCourses()));
    }

    // ------------------------------------------------------------------ writes invalidate

    @Override
    public void addStudent(Student student) {
        try {
            super.addStudent(student);
        } finally {
            invalidate();
        }
    }

    @Override
    public void addStudents(List<Student> students) {
        try {
            super.addStudents(students);
        } finally {
            invalidate();
        }
    }

    @Override
    public void removeStudent(String studentID) {
        try {
            super.removeStudent(studentID);
        } finally {
            invalidate();
        }
    }

    @Override
    public void updateStudent(String studentID, Student updatedStudent) {
        try {
            super.updateStudent(studentID, updatedStudent);
        } finally {
            invalidate();
        }
    }

    @Override
    public Student patchStudent(String studentID, StudentPatch patch) {
        try {
            return super.patchStudent(studentID, patch);
        } finally {
            invalidate();
        }
    }

    @Override
    public ImportResult importStudents(Path file, ConflictStrategy strategy) {
        try {
            return super.importStudents(file, strategy);
        } finally {
            invalidate();
        }
    }

    @Override
    public void saveCourse(Course course) {
        try {
            super.saveCourse(course);
        } finally {
            invalidate();
        }
    }

    @Override
    public boolean removeCourse(String courseCode) {
        try {
            return super.removeCourse(courseCode);
        } finally {
            invalidate();
        }
    }
}
