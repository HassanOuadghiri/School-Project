package com.sms.ui.controller;

import com.sms.domain.Course;
import com.sms.domain.Student;
import com.sms.domain.StudentSortField;
import com.sms.exception.QueryTimeoutException;
import com.sms.repository.DatabaseConfig;
import com.sms.service.ConflictStrategy;
import com.sms.service.SampleDataSeeder;
import com.sms.service.StudentManager;
import com.sms.service.StudentManagerDecorator;
import com.sms.service.StudentManagerImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class StudentControllerTest {

    private StudentManagerImpl manager;
    private FakeView view;
    private DirectTaskRunner runner;
    private StudentController controller;

    @BeforeEach
    void setUp() {
        StudentManagerImpl.shutdownInstance();
        manager = StudentManagerImpl.initialize(DatabaseConfig.inMemory("ctrl-" + UUID.randomUUID()));
        SampleDataSeeder.seedIfEmpty(manager);
        view = new FakeView();
        runner = new DirectTaskRunner();
        controller = new StudentController(manager, view, runner);
        controller.start();
    }

    @AfterEach
    void tearDown() {
        controller.stop();
        StudentManagerImpl.shutdownInstance();
    }

    private static StudentFormData form(String id, String name, int age, double grade) {
        return new StudentFormData(id, name, age, grade, LocalDate.of(2024, 9, 1), List.of("CS101"));
    }

    @Test
    void startLoadsFirstPageCoursesAndChart() {
        assertEquals(StudentController.DEFAULT_PAGE_SIZE, view.lastPage.items().size());
        assertEquals(60, view.lastPage.totalItems());
        assertFalse(view.lastSearchMode);
        assertEquals(60, view.chartData.size());
        assertEquals(8, view.courses.size());
        assertEquals(0, view.busyDepth, "busy indicator balanced");
        assertTrue(view.status.contains("60 student(s)"));
        assertThrows(NullPointerException.class, () -> new StudentController(null, view, runner));
    }

    @Test
    void pagingAndSorting() {
        controller.nextPage();
        assertEquals(1, controller.getPageIndex());
        controller.lastPage();
        assertEquals(2, controller.getPageIndex());
        controller.nextPage(); // no-op on last page
        assertEquals(2, controller.getPageIndex());
        assertEquals(10, view.lastPage.items().size());
        controller.previousPage();
        assertEquals(1, controller.getPageIndex());
        controller.firstPage();
        controller.previousPage(); // no-op
        assertEquals(0, controller.getPageIndex());
        controller.setPageSize(50);
        assertEquals(2, controller.getTotalPages());
        assertThrows(IllegalArgumentException.class, () -> controller.setPageSize(0));

        controller.sortBy(StudentSortField.GRADE);
        assertEquals(StudentSortField.GRADE, controller.getSortField());
        assertTrue(controller.isAscending());
        double first = view.lastPage.items().get(0).getGrade();
        controller.sortBy(StudentSortField.GRADE);
        assertFalse(controller.isAscending());
        assertTrue(view.lastPage.items().get(0).getGrade() >= first);
        assertThrows(NullPointerException.class, () -> controller.sortBy(null));
    }

    @Test
    void liveSearchAndReturnToBrowsing() {
        controller.search("emma");
        assertTrue(view.lastSearchMode);
        assertEquals(Optional.of("emma"), controller.getSearchQuery());
        assertTrue(view.lastPage.items().stream().allMatch(s -> s.getName().toLowerCase().contains("emma")));
        int matches = view.lastPage.items().size();
        controller.sortBy(StudentSortField.AGE); // sorting applies to search results
        assertEquals(matches, view.lastPage.items().size());
        controller.refresh();
        assertTrue(view.lastSearchMode);
        controller.backgroundRefresh(); // ignored while searching
        assertTrue(view.lastSearchMode);
        controller.search("  ");
        assertFalse(view.lastSearchMode);
        assertTrue(controller.getSearchQuery().isEmpty());
        controller.search(null); // already browsing: no-op
        controller.search("emma");
        controller.displayAll();
        assertFalse(view.lastSearchMode);
        controller.backgroundRefresh();
        assertEquals(60, view.lastPage.totalItems());
    }

    @Test
    void addStudentFromForm() {
        view.form = form("", "New Student", 22, 88.25);
        controller.addStudent();
        assertTrue(view.formCleared);
        assertEquals(61, manager.countStudents());
        assertEquals(61, view.lastPage.totalItems(), "refreshed through the observer");
        assertTrue(view.infos.get(0).startsWith("Student added"));

        view.confirmAnswer = false;
        view.form = form("", "Cancelled Person", 22, 50);
        controller.addStudent();
        assertEquals(61, manager.countStudents());
    }

    @Test
    void addStudentValidationAndDuplicateErrors() {
        view.form = form("", "B4d Name", 22, 50);
        controller.addStudent();
        assertEquals(List.of("name"), view.highlighted);
        assertTrue(view.errors.get(0).startsWith("Invalid input"));

        view.form = new StudentFormData("", "No Date", 22, 50, null, List.of());
        controller.addStudent();
        assertEquals("enrollmentDate", view.highlighted.get(1));

        view.form = form("STU0001", "Duplicate Person", 22, 50);
        controller.addStudent();
        assertTrue(view.errors.get(view.errors.size() - 1).contains("already exists"));
        assertEquals(60, manager.countStudents());
    }

    @Test
    void removeSelectedOrSearchedStudent() {
        view.selectedId = "STU0001";
        controller.removeStudent();
        assertTrue(manager.findStudent("STU0001").isEmpty());

        view.selectedId = null;
        view.chosenId = "STU0002";
        controller.removeStudent();
        assertTrue(manager.findStudent("STU0002").isEmpty());
        assertFalse(view.lastSearchFunction.apply("STU0003").isEmpty(), "picker receives the search function");

        view.chosenId = null;
        controller.removeStudent(); // cancelled picker
        view.chosenId = "STU0003";
        view.confirmAnswer = false;
        controller.removeStudent(); // declined
        assertTrue(manager.findStudent("STU0003").isPresent());

        view.confirmAnswer = true;
        view.chosenId = "NOPE1";
        controller.removeStudent();
        assertTrue(view.errors.get(view.errors.size() - 1).contains("No student found"));
        assertEquals(58, manager.countStudents());
    }

    @Test
    void updateThroughDialog() {
        view.selectedId = "STU0005";
        view.editor = s -> {
            Student copy = s.copy();
            copy.setGrade(99.5);
            return Optional.of(copy);
        };
        controller.updateStudent();
        assertEquals(99.5, manager.getStudent("STU0005").getGrade());
        assertTrue(view.logs.stream().anyMatch(l -> l.contains("Updated student STU0005 (version 2)")));

        view.editor = s -> Optional.empty(); // cancelled
        controller.updateStudent("STU0005");
        assertEquals(2, manager.getStudent("STU0005").getVersion());

        view.selectedId = null;
        view.chosenId = null;
        controller.updateStudent(); // nothing chosen
        controller.updateStudent("NOPE1");
        assertTrue(view.errors.get(view.errors.size() - 1).contains("No student found"));
    }

    @Test
    void staleUpdateOffersRetryWhichReloads() {
        view.selectedId = "STU0006";
        AtomicInteger dialogs = new AtomicInteger();
        view.editor = s -> {
            Student copy = s.copy();
            if (dialogs.incrementAndGet() == 1) {
                // someone else saves while the dialog is open
                manager.patchStudent("STU0006", com.sms.domain.StudentPatch.builder().age(40).build());
            }
            copy.setGrade(12.5);
            return Optional.of(copy);
        };
        view.retryAnswers = 1;
        controller.updateStudent();
        assertEquals(2, dialogs.get(), "dialog re-opened with fresh data");
        Student stored = manager.getStudent("STU0006");
        assertEquals(12.5, stored.getGrade());
        assertEquals(40, stored.getAge(), "concurrent change preserved because data was reloaded");
    }

    @Test
    void averageHistoryAndCourses() {
        controller.calculateAverage(AverageFilter.all());
        assertEquals(manager.calculateAverageGrade(), view.lastAverage);
        assertEquals(60, view.lastStats.count());
        controller.calculateAverage(new AverageFilter(AverageFilter.Mode.COURSE, "CS101", null, null));
        assertEquals(manager.calculateAverageGrade("CS101"), view.lastAverage);
        assertThrows(NullPointerException.class, () -> controller.calculateAverage(null));

        manager.patchStudent("STU0007", com.sms.domain.StudentPatch.builder().grade(50).build());
        view.selectedId = "STU0007";
        controller.showHistory();
        assertEquals(1, view.history.size());

        controller.saveCourse(new Course("ART101", "Art", 2));
        assertEquals(9, view.courses.size(), "courses reloaded via event");
        view.confirmAnswer = false;
        controller.removeCourse("ART101");
        assertEquals(9, manager.getAllCourses().size());
        view.confirmAnswer = true;
        controller.removeCourse("ART101");
        controller.removeCourse("ART101");
        assertEquals(8, view.courses.size());
        assertTrue(view.logs.stream().anyMatch(l -> l.contains("did not exist")));
    }

    @Test
    void exportImportAndBackup(@TempDir Path dir) throws Exception {
        view.file = null;
        controller.exportCsv(); // cancelled
        controller.importCsv(); // cancelled
        controller.backupDatabase(); // cancelled

        view.file = dir.resolve("all.csv");
        controller.exportCsv();
        assertTrue(Files.exists(view.file));
        assertTrue(view.infos.get(view.infos.size() - 1).contains("60 student(s) exported"));

        Path in = dir.resolve("in.csv");
        Files.writeString(in, "name,age,grade\nImported Person,20,70\nBad Row,5,70\n");
        view.file = in;
        view.strategy = null;
        controller.importCsv(); // strategy dialog cancelled
        view.strategy = ConflictStrategy.SKIP;
        controller.importCsv();
        assertEquals(61, manager.countStudents());
        assertTrue(view.infos.get(view.infos.size() - 1).contains("First problems"));

        view.file = dir.resolve("backup.db");
        controller.backupDatabase();
        assertTrue(Files.size(view.file) > 0);
    }

    @Test
    void errorMapping() {
        controller.handleError("Op", new IllegalArgumentException("bad arg"), null);
        assertEquals("Invalid input: bad arg", view.errors.get(0));
        controller.handleError("Op", new IllegalStateException("bug"), null);
        assertTrue(view.errors.get(1).startsWith("Unexpected error"));
        controller.handleError("Op", new QueryTimeoutException("busy", null), null);
        assertTrue(view.errors.get(2).startsWith("Op failed"), "no retry callback -> plain error");
        AtomicInteger retried = new AtomicInteger();
        view.retryAnswers = 1;
        controller.handleError("Op", new QueryTimeoutException("busy", null), retried::incrementAndGet);
        assertEquals(1, retried.get());
        controller.handleError("Op", new QueryTimeoutException("busy", null), retried::incrementAndGet);
        assertEquals(1, retried.get(), "user declined");
        controller.handleError("Op", new RuntimeException((String) null), null);
        assertTrue(view.logs.get(view.logs.size() - 1).contains("RuntimeException"));
    }

    @Test
    void backgroundRefreshErrorsAreSilent() {
        StudentManager failing = new StudentManagerDecorator(manager) {
            @Override
            public com.sms.service.Page<Student> getPage(int p, int s, StudentSortField f, boolean a) {
                throw new QueryTimeoutException("busy", null);
            }
        };
        FakeView v = new FakeView();
        StudentController c = new StudentController(failing, v, runner);
        c.backgroundRefresh();
        assertTrue(v.errors.isEmpty());
        c.refresh();
        assertEquals(1, v.errors.size());
    }

    @Test
    void averageFilterValidation() {
        assertThrows(IllegalArgumentException.class, () -> new AverageFilter(AverageFilter.Mode.COURSE, " ", null, null));
        assertThrows(IllegalArgumentException.class, () -> new AverageFilter(AverageFilter.Mode.DATE_RANGE, null,
                LocalDate.of(2024, 1, 2), LocalDate.of(2024, 1, 1)));
        assertThrows(NullPointerException.class, () -> new AverageFilter(null, null, null, null));
        AverageFilter range = new AverageFilter(AverageFilter.Mode.DATE_RANGE, null, LocalDate.of(2020, 1, 1), null);
        assertEquals("enrolled from 2020-01-01", range.describe());
        assertEquals("enrolled any time to 2020-01-01",
                new AverageFilter(AverageFilter.Mode.DATE_RANGE, null, null, LocalDate.of(2020, 1, 1)).describe());
        assertEquals("course CS101", new AverageFilter(AverageFilter.Mode.COURSE, "CS101", null, null).describe());
        assertEquals("all students", AverageFilter.all().describe());
        assertEquals("By course", AverageFilter.Mode.COURSE.toString());
        Student s = new Student("Q01", "Filter Person", 20, 50, LocalDate.of(2021, 1, 1), List.of("CS101"));
        assertTrue(AverageFilter.all().predicate().test(s));
        assertTrue(range.predicate().test(s));
        assertTrue(new AverageFilter(AverageFilter.Mode.COURSE, "CS101", null, null).predicate().test(s));
        assertEquals(List.of(), new StudentFormData("", "", 18, 0, null, null).courses());
    }
}
