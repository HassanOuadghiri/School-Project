package com.sms.ui.controller;

import com.sms.domain.Course;
import com.sms.domain.Student;
import com.sms.domain.StudentFactory;
import com.sms.domain.StudentSortField;
import com.sms.exception.StudentManagementException;
import com.sms.exception.ValidationException;
import com.sms.service.ConflictStrategy;
import com.sms.service.GradeStatistics;
import com.sms.service.ImportResult;
import com.sms.service.Page;
import com.sms.service.StudentEvent;
import com.sms.service.StudentEventListener;
import com.sms.service.StudentManager;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The "C" of MVC: turns user actions coming from the {@link StudentView} into calls on the
 * {@link StudentManager} (the model) and pushes results back to the view.
 *
 * <ul>
 *     <li>All database work runs through the {@link TaskRunner}, i.e. on a background thread
 *     (SwingWorker), so the window never freezes.</li>
 *     <li>The controller observes the manager ({@link StudentEventListener}); the table, chart and
 *     course lists are refreshed in response to change events rather than after each action, so
 *     changes made by any component (or a background import) show up consistently.</li>
 *     <li>Errors are mapped to user friendly dialogs; transient ones offer a "Retry".</li>
 * </ul>
 */
public class StudentController implements StudentEventListener {

    /** Logger of this class. */
    private static final Logger LOG = Logger.getLogger(StudentController.class.getName());

    /** Page sizes offered by the view. */
    public static final List<Integer> PAGE_SIZES = List.of(10, 25, 50, 100);
    /** Default page size. */
    public static final int DEFAULT_PAGE_SIZE = 25;

    /** The model (service). */
    private final StudentManager manager;
    /** The view. */
    private final StudentView view;
    /** Runs work in the background. */
    private final TaskRunner runner;
    /** Creates students from form data. */
    private final StudentFactory factory;

    /** Current 0-based page. */
    private int pageIndex;
    /** Rows per page. */
    private int pageSize = DEFAULT_PAGE_SIZE;
    /** Number of pages of the last loaded page. */
    private int totalPages = 1;
    /** Current sort field. */
    private StudentSortField sortField = StudentSortField.NAME;
    /** Sort direction. */
    private boolean ascending = true;
    /** Active search text, {@code null} while browsing pages. */
    private String searchQuery;
    /** Incremented per search so results of an outdated (slower) search are discarded. */
    private final AtomicInteger searchSequence = new AtomicInteger();

    /**
     * Creates the controller.
     *
     * @param manager the model
     * @param view    the view
     * @param runner  background task runner
     */
    public StudentController(StudentManager manager, StudentView view, TaskRunner runner) {
        this.manager = Objects.requireNonNull(manager, "manager");
        this.view = Objects.requireNonNull(view, "view");
        this.runner = Objects.requireNonNull(runner, "runner");
        this.factory = StudentFactory.getDefault();
    }

    /**
     * Subscribes to model events and loads the initial data.
     */
    public void start() {
        manager.addStudentListener(this);
        loadCourses();
        refresh();
        refreshChart();
        view.log("Application started");
    }

    /**
     * Unsubscribes from the model.
     */
    public void stop() {
        manager.removeStudentListener(this);
    }

    // ================================================================== observer

    /**
     * Reacts to committed changes: refreshes table and chart (and courses when they changed).
     * Called on a worker thread; hops to the UI thread.
     *
     * @param event the change
     */
    @Override
    public void onStudentEvent(StudentEvent event) {
        runner.runOnUi(() -> {
            if (event.type() == StudentEvent.Type.COURSES_CHANGED || event.type() == StudentEvent.Type.IMPORTED
                    || event.type() == StudentEvent.Type.ADDED || event.type() == StudentEvent.Type.UPDATED) {
                loadCourses(); // new course codes may have been auto-created
            }
            refresh();
            refreshChart();
        });
    }

    // ================================================================== browsing

    /**
     * Reloads the current view (current page, or current search results).
     */
    public void refresh() {
        if (searchQuery != null) {
            runSearch(searchQuery);
        } else {
            loadPage();
        }
    }

    /**
     * "Display All Students": leaves search mode and shows the first page.
     */
    public void displayAll() {
        searchQuery = null;
        pageIndex = 0;
        loadPage();
        refreshChart();
    }

    /** Loads the current page in the background. */
    private void loadPage() {
        int requested = pageIndex;
        run("Loading students", () -> manager.getPage(requested, pageSize, sortField, ascending), page -> {
            pageIndex = page.pageIndex();
            totalPages = page.totalPages();
            view.showStudents(page, false);
            view.setStatus(page.totalItems() + " student(s) - page " + (pageIndex + 1) + " of " + totalPages
                    + " - sorted by " + sortField + (ascending ? " ▲" : " ▼"));
        }, null);
    }

    /**
     * Goes to the next page (if any).
     */
    public void nextPage() {
        if (pageIndex + 1 < totalPages) {
            pageIndex++;
            loadPage();
        }
    }

    /**
     * Goes to the previous page (if any).
     */
    public void previousPage() {
        if (pageIndex > 0) {
            pageIndex--;
            loadPage();
        }
    }

    /**
     * Goes to the first page.
     */
    public void firstPage() {
        pageIndex = 0;
        loadPage();
    }

    /**
     * Goes to the last page.
     */
    public void lastPage() {
        pageIndex = Math.max(0, totalPages - 1);
        loadPage();
    }

    /**
     * Changes the page size and returns to page 1.
     *
     * @param size rows per page (≥ 1)
     */
    public void setPageSize(int size) {
        if (size < 1) {
            throw new IllegalArgumentException("page size must be >= 1");
        }
        pageSize = size;
        pageIndex = 0;
        loadPage();
    }

    /**
     * Sorts by a field; choosing the current field again reverses the direction.
     *
     * @param field the sort field
     */
    public void sortBy(StudentSortField field) {
        Objects.requireNonNull(field, "field");
        if (field == sortField) {
            ascending = !ascending;
        } else {
            sortField = field;
            ascending = true;
        }
        pageIndex = 0;
        if (searchQuery == null) {
            loadPage();
        } else {
            runSearch(searchQuery);
        }
    }

    /**
     * Live search; a blank query returns to the paginated list.
     *
     * @param query search text
     */
    public void search(String query) {
        if (query == null || query.isBlank()) {
            if (searchQuery != null) {
                searchQuery = null;
                pageIndex = 0;
                loadPage();
            }
            return;
        }
        searchQuery = query.trim();
        runSearch(searchQuery);
    }

    /**
     * Runs a search in the background; outdated results are dropped.
     *
     * @param query search text
     */
    private void runSearch(String query) {
        int seq = searchSequence.incrementAndGet();
        StudentSortField field = sortField;
        boolean asc = ascending;
        run("Searching '" + query + "'", () -> manager.searchStudents(query), results -> {
            if (seq != searchSequence.get()) {
                return; // a newer search is on its way
            }
            if (field != StudentSortField.NAME || !asc) {
                results.sort(field.comparator(asc)); // relevance order is kept for the default sort
            }
            view.showStudents(new Page<>(results, 0, Math.max(1, results.size()), results.size()), true);
            view.setStatus(results.size() + " match(es) for '" + query + "'");
        }, null);
    }

    /**
     * Refreshes the chart tab with all students.
     */
    public void refreshChart() {
        run("Loading chart data", manager::displayAllStudents, view::showChartData, null);
    }

    /**
     * Reloads the course lists.
     */
    public void loadCourses() {
        run("Loading courses", manager::getAllCourses, view::showCourses, null);
    }

    /**
     * Periodic refresh triggered by a timer; errors are only logged (no dialogs).
     */
    public void backgroundRefresh() {
        if (searchQuery != null) {
            return; // do not disturb the user's search results
        }
        int requested = pageIndex;
        runner.run("Background refresh", () -> manager.getPage(requested, pageSize, sortField, ascending), page -> {
            if (page.pageIndex() == pageIndex) {
                totalPages = page.totalPages();
                view.showStudents(page, false);
            }
        }, e -> LOG.log(Level.FINE, "Background refresh failed", e));
    }

    // ================================================================== CRUD actions

    /**
     * "Add Student": validates the form, asks for confirmation and inserts in the background.
     */
    public void addStudent() {
        StudentFormData data = view.getFormData();
        Student student;
        try {
            student = factory.create(data.studentId(), data.name(), data.age(), data.grade(),
                    data.enrollmentDate(), data.courses());
        } catch (ValidationException e) {
            handleError("Add student", e, null);
            return;
        }
        if (!view.confirm("Add student", "Add " + student.getName() + " (ID " + student.getStudentID() + ")?")) {
            return;
        }
        run("Adding " + student.getName(), () -> {
            manager.addStudent(student);
            return student;
        }, s -> {
            view.clearForm();
            view.setStatus("Added " + s.getName());
            view.log("Added student " + s.getStudentID() + " - " + s.getName());
            view.showInfo("Student added", s.getName() + " was added with ID " + s.getStudentID() + ".");
        }, this::addStudent);
    }

    /**
     * "Remove Student": uses the selected row or lets the user search for a student, then asks for
     * confirmation.
     */
    public void removeStudent() {
        Optional<String> id = view.getSelectedStudentId()
                .or(() -> view.chooseStudent("Remove student - search", manager::searchStudents));
        if (id.isEmpty()) {
            return;
        }
        String studentId = id.get();
        if (!view.confirm("Remove student", "Permanently remove student " + studentId
                + " and all enrollments?\nThis cannot be undone (the last state is kept in the history).")) {
            return;
        }
        run("Removing " + studentId, () -> {
            manager.removeStudent(studentId);
            return studentId;
        }, removed -> {
            view.setStatus("Removed " + removed);
            view.log("Removed student " + removed);
        }, this::removeStudent);
    }

    /**
     * "Update Student": loads the current data from the database, opens the modal edit dialog and
     * saves the result (optimistic locking protects against concurrent edits).
     */
    public void updateStudent() {
        Optional<String> id = view.getSelectedStudentId()
                .or(() -> view.chooseStudent("Update student - search", manager::searchStudents));
        id.ifPresent(this::updateStudent);
    }

    /**
     * Edits a specific student.
     *
     * @param studentId the student
     */
    public void updateStudent(String studentId) {
        record EditData(Student student, List<Course> courses) {
        }
        run("Loading " + studentId, () -> new EditData(manager.getStudent(studentId), manager.getAllCourses()), data ->
                view.editStudent(data.student(), data.courses()).ifPresent(edited ->
                        run("Saving " + studentId, () -> {
                            manager.updateStudent(studentId, edited);
                            return edited;
                        }, saved -> {
                            view.setStatus("Updated " + saved.getName());
                            view.log("Updated student " + saved.getStudentID() + " (version " + saved.getVersion() + ")");
                        }, () -> updateStudent(studentId))),
                null);
    }

    /**
     * Shows the change history of the selected (or searched) student.
     */
    public void showHistory() {
        Optional<String> id = view.getSelectedStudentId()
                .or(() -> view.chooseStudent("History - search", manager::searchStudents));
        id.ifPresent(studentId -> run("Loading history", () -> manager.getHistory(studentId),
                history -> view.showHistory(studentId, history), null));
    }

    // ================================================================== statistics

    /**
     * "Calculate Average" with a filter.
     *
     * @param filter which students to include
     */
    public void calculateAverage(AverageFilter filter) {
        Objects.requireNonNull(filter, "filter");
        record Result(double average, GradeStatistics statistics) {
        }
        run("Calculating average", () -> new Result(
                manager.calculateAverageGrade(filter.predicate()), manager.getStatistics(filter.predicate())), r -> {
            view.showAverage(r.average(), r.statistics(), filter);
            view.log(String.format(java.util.Locale.ROOT, "Average grade (%s): %.2f over %d student(s)",
                    filter.describe(), r.average(), r.statistics().count()));
        }, null);
    }

    // ================================================================== files

    /**
     * "Export to CSV".
     */
    public void exportCsv() {
        view.chooseFile(true, "Export students to CSV", "students-" + LocalDate.now() + ".csv", "csv")
                .ifPresent(file -> run("Exporting", () -> manager.exportStudents(file), count -> {
                    view.log("Exported " + count + " student(s) to " + file);
                    view.showInfo("Export finished", count + " student(s) exported to\n" + file);
                }, null));
    }

    /**
     * "Import from CSV".
     */
    public void importCsv() {
        Optional<Path> file = view.chooseFile(false, "Import students from CSV", null, "csv");
        if (file.isEmpty()) {
            return;
        }
        Optional<ConflictStrategy> strategy = view.chooseConflictStrategy();
        if (strategy.isEmpty()) {
            return;
        }
        run("Importing " + file.get().getFileName(), () -> manager.importStudents(file.get(), strategy.get()),
                (ImportResult result) -> {
                    view.log("Import " + file.get().getFileName() + ": " + result.summary());
                    result.errors().forEach(e -> view.log("  skipped " + e));
                    StringBuilder msg = new StringBuilder(result.summary());
                    if (!result.errors().isEmpty()) {
                        msg.append("\n\nFirst problems:\n");
                        result.errors().stream().limit(8).forEach(e -> msg.append("• ").append(e).append('\n'));
                        msg.append("\n(See the Activity Log tab for all details.)");
                    }
                    view.showInfo("Import finished", msg.toString());
                }, null);
    }

    /**
     * Creates a database backup.
     */
    public void backupDatabase() {
        view.chooseFile(true, "Back up database", "students-backup-" + LocalDate.now() + ".db", "db")
                .ifPresent(file -> run("Backing up", () -> {
                    manager.backupDatabase(file);
                    return file;
                }, f -> {
                    view.log("Database backed up to " + f);
                    view.showInfo("Backup finished", "Database saved to\n" + f);
                }, null));
    }

    // ================================================================== courses

    /**
     * Adds or updates a course.
     *
     * @param course the course
     */
    public void saveCourse(Course course) {
        run("Saving course", () -> {
            manager.saveCourse(course);
            return course;
        }, c -> view.log("Saved course " + c.displayLabel()), null);
    }

    /**
     * Deletes a course after confirmation.
     *
     * @param courseCode the course
     */
    public void removeCourse(String courseCode) {
        if (!view.confirm("Delete course", "Delete course " + courseCode + "?\nAll enrollments in it are removed.")) {
            return;
        }
        run("Deleting course", () -> manager.removeCourse(courseCode),
                removed -> view.log(removed ? "Deleted course " + courseCode : "Course " + courseCode + " did not exist"), null);
    }

    // ================================================================== state (for the view and tests)

    /**
     * Returns current 0-based page index.
     *
     * @return current 0-based page index
     */
    public int getPageIndex() {
        return pageIndex;
    }

    /**
     * Returns current page size.
     *
     * @return current page size
     */
    public int getPageSize() {
        return pageSize;
    }

    /**
     * Returns number of pages of the last loaded page.
     *
     * @return number of pages of the last loaded page
     */
    public int getTotalPages() {
        return totalPages;
    }

    /**
     * Returns current sort field.
     *
     * @return current sort field
     */
    public StudentSortField getSortField() {
        return sortField;
    }

    /**
     * Returns current sort direction.
     *
     * @return current sort direction
     */
    public boolean isAscending() {
        return ascending;
    }

    /**
     * Returns active search query, or empty when browsing.
     *
     * @return active search query, or empty when browsing
     */
    public Optional<String> getSearchQuery() {
        return Optional.ofNullable(searchQuery);
    }

    // ================================================================== helpers

    /**
     * Runs a task with the busy indicator and central error handling.
     *
     * @param description status text
     * @param task        background work
     * @param onSuccess   UI callback with the result
     * @param retry       action to repeat when the user chooses "Retry" (may be {@code null})
     * @param <T>         result type
     */
    private <T> void run(String description, Callable<T> task, Consumer<T> onSuccess, Runnable retry) {
        view.setBusy(true, description + "…");
        runner.run(description, task, result -> {
            view.setBusy(false, "");
            onSuccess.accept(result);
        }, error -> {
            view.setBusy(false, "");
            handleError(description, error, retry);
        });
    }

    /**
     * Converts an exception into user feedback.
     *
     * @param action what the user tried to do
     * @param error  the failure
     * @param retry  action to repeat on "Retry", or {@code null}
     */
    void handleError(String action, Throwable error, Runnable retry) {
        String message = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
        view.log("ERROR - " + action + ": " + message);
        if (error instanceof ValidationException ve) {
            LOG.fine(() -> "Validation failed: " + message);
            view.highlightInvalidField(ve.getField());
            view.showError("Invalid input", message);
        } else if (error instanceof StudentManagementException sme) {
            LOG.log(Level.WARNING, action + " failed: " + message);
            if (sme.isRetryable() && retry != null) {
                if (view.askRetry(action + " failed", message + "\n\nDo you want to try again?")) {
                    retry.run();
                }
            } else {
                view.showError(action + " failed", message);
            }
        } else if (error instanceof IllegalArgumentException) {
            view.showError("Invalid input", message);
        } else {
            LOG.log(Level.SEVERE, "Unexpected error during " + action, error);
            view.showError("Unexpected error", action + " failed unexpectedly:\n" + error);
        }
    }
}
