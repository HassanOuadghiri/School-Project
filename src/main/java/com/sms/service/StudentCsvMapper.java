package com.sms.service;

import com.sms.domain.Student;
import com.sms.domain.StudentFactory;
import com.sms.exception.CsvException;
import com.sms.exception.StudentManagementException;
import com.sms.util.CsvUtil;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Converts students to and from CSV.
 *
 * <p>Format (header required, column order free, names case-insensitive):</p>
 * <pre>
 * studentID,name,age,grade,enrollmentDate,courses
 * S1A2B3C4D5E6,Jane Doe,21,88.50,2024-09-02,CS101=91.5;MATH201
 * </pre>
 * <p>{@code name}, {@code age} and {@code grade} are mandatory; a missing ID is generated, a
 * missing date means today. Courses are {@code ;}-separated, optionally with {@code =grade}.</p>
 */
public final class StudentCsvMapper {

    /** Column names written by the exporter. */
    public static final List<String> HEADER = List.of("studentID", "name", "age", "grade", "enrollmentDate", "courses");
    /** Columns that must be present in an imported file. */
    private static final List<String> REQUIRED = List.of("name", "age", "grade");

    /** Utility class - not instantiable. */
    private StudentCsvMapper() {
    }

    /**
     * A successfully parsed row.
     *
     * @param lineNumber 1-based line number
     * @param student    the validated student
     */
    public record ParsedRow(int lineNumber, Student student) {
    }

    /**
     * Result of reading a file.
     *
     * @param rows   valid rows
     * @param errors invalid rows
     */
    public record ParsedFile(List<ParsedRow> rows, List<ImportResult.RowError> errors) {
    }

    /**
     * Writes students to a file. The data is written to a temporary file first and then moved over
     * the target, so a failure never leaves a half written file behind.
     *
     * @param file     target
     * @param students students to write
     * @throws CsvException on I/O errors
     */
    public static void write(Path file, List<Student> students) {
        Path absolute = file.toAbsolutePath();
        if (Files.isDirectory(absolute)) {
            throw new CsvException("Cannot write " + file + ": it is a directory", 0, null);
        }
        Path tmp = null;
        try {
            if (absolute.getParent() != null) {
                Files.createDirectories(absolute.getParent());
            }
            tmp = Files.createTempFile(absolute.getParent(), ".export-", ".csv.tmp");
            try (BufferedWriter w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                w.write(CsvUtil.formatRecord(HEADER));
                w.newLine();
                for (Student s : students) {
                    w.write(CsvUtil.formatRecord(toFields(s)));
                    w.newLine();
                }
            }
            Files.move(tmp, absolute, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new CsvException("Cannot write " + file + ": " + describe(e), 0, e);
        } finally {
            if (tmp != null) {
                try {
                    Files.deleteIfExists(tmp);
                } catch (IOException ignored) {
                    // best effort clean-up
                }
            }
        }
    }

    /**
     * Converts a student to CSV field values.
     *
     * @param s the student
     * @return values in {@link #HEADER} order
     */
    public static List<String> toFields(Student s) {
        String courses = s.getCourses().stream()
                .map(c -> s.getCourseGrade(c).map(g -> c + "=" + g).orElse(c))
                .collect(Collectors.joining(";"));
        return List.of(s.getStudentID(), s.getName(), String.valueOf(s.getAge()),
                String.format(Locale.ROOT, "%.2f", s.getGrade()), s.getEnrollmentDate().toString(), courses);
    }

    /**
     * Reads and validates a file.
     *
     * @param file source
     * @return valid rows and row errors
     * @throws CsvException if the file cannot be read, is empty or lacks required columns
     */
    public static ParsedFile read(Path file) {
        String text;
        try {
            text = Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new CsvException("Cannot read " + file + ": " + describe(e), 0, e);
        }
        return parse(text);
    }

    /**
     * Parses and validates CSV text.
     *
     * @param text CSV content
     * @return valid rows and row errors
     * @throws CsvException if the content is empty or lacks required columns
     */
    public static ParsedFile parse(String text) {
        if (text.startsWith("﻿")) {
            text = text.substring(1); // UTF-8 BOM written by Excel
        }
        List<CsvUtil.CsvRecord> records = CsvUtil.parse(text);
        if (records.isEmpty()) {
            throw new CsvException("File is empty", 0, null);
        }
        Map<String, Integer> columns = new HashMap<>();
        List<String> header = records.get(0).fields();
        for (int i = 0; i < header.size(); i++) {
            columns.put(header.get(i).trim().toLowerCase(Locale.ROOT), i);
        }
        List<String> missing = REQUIRED.stream().filter(r -> !columns.containsKey(r)).toList();
        if (!missing.isEmpty()) {
            throw new CsvException("Missing required column(s) " + missing + " in header " + header, 1, null);
        }

        List<ParsedRow> rows = new ArrayList<>();
        List<ImportResult.RowError> errors = new ArrayList<>();
        StudentFactory factory = StudentFactory.getDefault();
        for (CsvUtil.CsvRecord rec : records.subList(1, records.size())) {
            List<String> f = rec.fields();
            if (f.stream().allMatch(String::isBlank)) {
                continue;
            }
            try {
                String coursesCell = cell(f, columns, "courses").orElse("");
                Map<String, Double> grades = new HashMap<>();
                List<String> codes = new ArrayList<>();
                for (String token : StudentFactory.parseCourses(coursesCell)) {
                    String[] parts = token.split("=", 2);
                    codes.add(parts[0].trim());
                    if (parts.length == 2 && !parts[1].isBlank()) {
                        grades.put(parts[0].trim().toUpperCase(Locale.ROOT), StudentFactory.parseGrade(parts[1]));
                    }
                }
                Student s = factory.fromStrings(
                        cell(f, columns, "studentid").orElse(""),
                        cell(f, columns, "name").orElse(""),
                        cell(f, columns, "age").orElse(""),
                        cell(f, columns, "grade").orElse(""),
                        cell(f, columns, "enrollmentdate").orElse(""),
                        String.join(";", codes));
                grades.forEach(s::setCourseGrade);
                rows.add(new ParsedRow(rec.lineNumber(), s));
            } catch (StudentManagementException e) {
                errors.add(new ImportResult.RowError(rec.lineNumber(), e.getMessage()));
            }
        }
        return new ParsedFile(rows, errors);
    }

    /**
     * Reads a named cell of a record.
     *
     * @param fields  record fields
     * @param columns header name → index
     * @param name    lower-case column name
     * @return the trimmed value, empty if the column is absent
     */
    private static Optional<String> cell(List<String> fields, Map<String, Integer> columns, String name) {
        Integer idx = columns.get(name);
        if (idx == null || idx >= fields.size()) {
            return Optional.empty();
        }
        return Optional.of(fields.get(idx).trim());
    }

    /**
     * Short, user friendly description of an I/O error.
     *
     * @param e the error
     * @return description
     */
    private static String describe(IOException e) {
        if (e instanceof NoSuchFileException) {
            return "file not found";
        }
        if (e instanceof AccessDeniedException) {
            return "access denied";
        }
        return e.getMessage();
    }
}
