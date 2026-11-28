package com.sms.service;

import com.sms.domain.Course;
import com.sms.domain.Student;
import com.sms.domain.StudentPatch;
import com.sms.domain.StudentSortField;
import com.sms.repository.HistoryEntry;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * <b>Decorator pattern</b> base class: implements {@link StudentManager} by forwarding every call to
 * a wrapped instance. Sub-classes override only what they extend (logging, caching, ...), and
 * decorators can be stacked:
 *
 * <pre>{@code
 * StudentManager manager = new LoggingStudentManager(new CachingStudentManager(StudentManagerImpl.getInstance()));
 * }</pre>
 *
 * <p>Default methods of the interface are not overridden; they call the overridden abstract
 * methods, so they automatically go through the decorator chain.</p>
 */
public abstract class StudentManagerDecorator implements StudentManager {

    /** The wrapped manager. */
    protected final StudentManager delegate;

    /**
     * Wraps a manager.
     *
     * @param delegate the manager to decorate
     */
    protected StudentManagerDecorator(StudentManager delegate) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
    }

    /**
     * Returns the wrapped manager.
     *
     * @return the delegate
     */
    public StudentManager getDelegate() {
        return delegate;
    }

    @Override
    public void addStudent(Student student) {
        delegate.addStudent(student);
    }

    @Override
    public void addStudents(List<Student> students) {
        delegate.addStudents(students);
    }

    @Override
    public void removeStudent(String studentID) {
        delegate.removeStudent(studentID);
    }

    @Override
    public void updateStudent(String studentID, Student updatedStudent) {
        delegate.updateStudent(studentID, updatedStudent);
    }

    @Override
    public Student patchStudent(String studentID, StudentPatch patch) {
        return delegate.patchStudent(studentID, patch);
    }

    @Override
    public Optional<Student> findStudent(String studentID) {
        return delegate.findStudent(studentID);
    }

    @Override
    public ArrayList<Student> displayAllStudents(StudentSortField sortField, boolean ascending) {
        return delegate.displayAllStudents(sortField, ascending);
    }

    @Override
    public Page<Student> getPage(int pageIndex, int pageSize, StudentSortField sortField, boolean ascending) {
        return delegate.getPage(pageIndex, pageSize, sortField, ascending);
    }

    @Override
    public long countStudents() {
        return delegate.countStudents();
    }

    @Override
    public ArrayList<Student> searchStudents(String query) {
        return delegate.searchStudents(query);
    }

    @Override
    public double calculateAverageGrade(Predicate<Student> filter) {
        return delegate.calculateAverageGrade(filter);
    }

    @Override
    public double getCachedAverageGrade() {
        return delegate.getCachedAverageGrade();
    }

    @Override
    public GradeStatistics getStatistics(Predicate<Student> filter) {
        return delegate.getStatistics(filter);
    }

    @Override
    public double calculateGPA(String studentID) {
        return delegate.calculateGPA(studentID);
    }

    @Override
    public int exportStudents(Path file) {
        return delegate.exportStudents(file);
    }

    @Override
    public ImportResult importStudents(Path file, ConflictStrategy strategy) {
        return delegate.importStudents(file, strategy);
    }

    @Override
    public List<Course> getAllCourses() {
        return delegate.getAllCourses();
    }

    @Override
    public void saveCourse(Course course) {
        delegate.saveCourse(course);
    }

    @Override
    public boolean removeCourse(String courseCode) {
        return delegate.removeCourse(courseCode);
    }

    @Override
    public List<HistoryEntry> getHistory(String studentID) {
        return delegate.getHistory(studentID);
    }

    @Override
    public void backupDatabase(Path target) {
        delegate.backupDatabase(target);
    }

    @Override
    public void addStudentListener(StudentEventListener listener) {
        delegate.addStudentListener(listener);
    }

    @Override
    public void removeStudentListener(StudentEventListener listener) {
        delegate.removeStudentListener(listener);
    }
}
