package com.sms.ui.controller;

import com.sms.domain.Course;
import com.sms.domain.Student;
import com.sms.repository.HistoryEntry;
import com.sms.service.ConflictStrategy;
import com.sms.service.GradeStatistics;
import com.sms.service.Page;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/** Recording test double for {@link StudentView} with scripted answers. */
class FakeView implements StudentView {

    Page<Student> lastPage;
    boolean lastSearchMode;
    List<Student> chartData;
    Double lastAverage;
    GradeStatistics lastStats;
    List<Course> courses;
    List<HistoryEntry> history;
    final List<String> infos = new ArrayList<>();
    final List<String> errors = new ArrayList<>();
    final List<String> logs = new ArrayList<>();
    final List<String> highlighted = new ArrayList<>();
    String status;
    int busyDepth;
    boolean formCleared;

    // scripted answers
    boolean confirmAnswer = true;
    int retryAnswers;
    StudentFormData form;
    String selectedId;
    String chosenId;
    Function<String, List<Student>> lastSearchFunction;
    Function<Student, Optional<Student>> editor = s -> Optional.empty();
    Path file;
    ConflictStrategy strategy = ConflictStrategy.SKIP;

    @Override
    public void showStudents(Page<Student> page, boolean searchMode) {
        lastPage = page;
        lastSearchMode = searchMode;
    }

    @Override
    public void showChartData(List<Student> students) {
        chartData = students;
    }

    @Override
    public void showAverage(double average, GradeStatistics statistics, AverageFilter filter) {
        lastAverage = average;
        lastStats = statistics;
    }

    @Override
    public void showCourses(List<Course> c) {
        courses = c;
    }

    @Override
    public void showHistory(String studentId, List<HistoryEntry> h) {
        history = h;
    }

    @Override
    public void setBusy(boolean busy, String message) {
        busyDepth += busy ? 1 : -1;
    }

    @Override
    public void setStatus(String message) {
        status = message;
    }

    @Override
    public void log(String message) {
        logs.add(message);
    }

    @Override
    public void showInfo(String title, String message) {
        infos.add(title + ": " + message);
    }

    @Override
    public void showError(String title, String message) {
        errors.add(title + ": " + message);
    }

    @Override
    public void highlightInvalidField(String field) {
        highlighted.add(field);
    }

    @Override
    public boolean confirm(String title, String message) {
        return confirmAnswer;
    }

    @Override
    public boolean askRetry(String title, String message) {
        errors.add(title + ": " + message);
        if (retryAnswers > 0) {
            retryAnswers--;
            return true;
        }
        return false;
    }

    @Override
    public StudentFormData getFormData() {
        return form;
    }

    @Override
    public void clearForm() {
        formCleared = true;
    }

    @Override
    public Optional<String> getSelectedStudentId() {
        return Optional.ofNullable(selectedId);
    }

    @Override
    public Optional<String> chooseStudent(String title, Function<String, List<Student>> search) {
        lastSearchFunction = search;
        return Optional.ofNullable(chosenId);
    }

    @Override
    public Optional<Student> editStudent(Student student, List<Course> c) {
        return editor.apply(student);
    }

    @Override
    public Optional<Path> chooseFile(boolean save, String title, String suggestedName, String extension) {
        return Optional.ofNullable(file);
    }

    @Override
    public Optional<ConflictStrategy> chooseConflictStrategy() {
        return Optional.ofNullable(strategy);
    }
}
