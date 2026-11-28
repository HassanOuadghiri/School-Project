package com.sms.ui.controller;

import com.sms.domain.Course;
import com.sms.domain.Student;
import com.sms.repository.HistoryEntry;
import com.sms.service.ConflictStrategy;
import com.sms.service.GradeStatistics;
import com.sms.service.Page;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * The "V" of MVC as seen by {@link StudentController}: a passive view that only displays data and
 * asks the user questions. {@link com.sms.ui.view.MainFrame} implements it with Swing; the tests
 * implement it with a simple recording fake. All methods are called on the UI thread.
 */
public interface StudentView {

    /**
     * Shows a page of students in the table.
     *
     * @param page       the page
     * @param searchMode {@code true} if the rows are search results (pagination disabled)
     */
    void showStudents(Page<Student> page, boolean searchMode);

    /**
     * Shows all students in the chart tab.
     *
     * @param students every student
     */
    void showChartData(List<Student> students);

    /**
     * Shows the result of "Calculate Average".
     *
     * @param average    the outlier-filtered average
     * @param statistics detailed statistics of the same students
     * @param filter     the filter that was used
     */
    void showAverage(double average, GradeStatistics statistics, AverageFilter filter);

    /**
     * Updates the course lists (form, filters).
     *
     * @param courses all courses
     */
    void showCourses(List<Course> courses);

    /**
     * Shows a student's change history.
     *
     * @param studentId the student
     * @param history   archived versions, newest first
     */
    void showHistory(String studentId, List<HistoryEntry> history);

    /**
     * Shows or hides the busy indicator.
     *
     * @param busy    whether work is in progress
     * @param message status text
     */
    void setBusy(boolean busy, String message);

    /**
     * Writes to the status bar.
     *
     * @param message the text
     */
    void setStatus(String message);

    /**
     * Writes a line to the activity log tab.
     *
     * @param message the text (a timestamp is added by the view)
     */
    void log(String message);

    /**
     * Shows an information message.
     *
     * @param title   dialog title
     * @param message text
     */
    void showInfo(String title, String message);

    /**
     * Shows an error message.
     *
     * @param title   dialog title
     * @param message text
     */
    void showError(String title, String message);

    /**
     * Marks a form field as invalid (e.g. red border + focus).
     *
     * @param field field name as used by {@link com.sms.exception.ValidationException#getField()}
     */
    void highlightInvalidField(String field);

    /**
     * Asks a yes/no question.
     *
     * @param title   dialog title
     * @param message question
     * @return {@code true} on "yes"
     */
    boolean confirm(String title, String message);

    /**
     * Offers to retry a failed operation.
     *
     * @param title   dialog title
     * @param message error description
     * @return {@code true} if the user wants to retry
     */
    boolean askRetry(String title, String message);

    /**
     * Reads the input form.
     *
     * @return the entered values
     */
    StudentFormData getFormData();

    /**
     * Clears the input form.
     */
    void clearForm();

    /**
     * Returns the ID of the student selected in the table.
     *
     * @return the ID or empty
     */
    Optional<String> getSelectedStudentId();

    /**
     * Lets the user pick a student with a searchable list.
     *
     * @param title  dialog title
     * @param search search function (query → matches)
     * @return the chosen student's ID or empty if cancelled
     */
    Optional<String> chooseStudent(String title, Function<String, List<Student>> search);

    /**
     * Opens the modal edit dialog, pre-filled with {@code student}.
     *
     * @param student current data
     * @param courses available courses
     * @return the edited student, or empty if cancelled
     */
    Optional<Student> editStudent(Student student, List<Course> courses);

    /**
     * Shows a file chooser.
     *
     * @param save          {@code true} for a save dialog
     * @param title         dialog title
     * @param suggestedName file name suggestion
     * @param extension     file extension filter, e.g. {@code "csv"}
     * @return the chosen file or empty
     */
    Optional<Path> chooseFile(boolean save, String title, String suggestedName, String extension);

    /**
     * Asks how to handle existing IDs during import.
     *
     * @return the strategy or empty if cancelled
     */
    Optional<ConflictStrategy> chooseConflictStrategy();
}
