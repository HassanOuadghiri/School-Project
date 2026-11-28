package com.sms.service;

import com.sms.domain.GradeScale;
import com.sms.domain.Student;
import com.sms.util.Statistics;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Stateless, stream based analytics over student collections. Used by the service for statistics
 * and by the GUI for its charts. All methods are pure functions, which makes them easy to test.
 */
public final class StudentAnalytics {

    /** Utility class - not instantiable. */
    private StudentAnalytics() {
    }

    /**
     * Predicate selecting students enrolled in a course.
     *
     * @param courseCode the course
     * @return the predicate
     */
    public static Predicate<Student> inCourse(String courseCode) {
        return s -> s.isEnrolledIn(courseCode);
    }

    /**
     * Predicate selecting students enrolled between two dates (inclusive; {@code null} = open end).
     *
     * @param from first date or {@code null}
     * @param to   last date or {@code null}
     * @return the predicate
     */
    public static Predicate<Student> enrolledBetween(LocalDate from, LocalDate to) {
        return s -> (from == null || !s.getEnrollmentDate().isBefore(from))
                && (to == null || !s.getEnrollmentDate().isAfter(to));
    }

    /**
     * Computes summary statistics.
     *
     * @param students students
     * @return the statistics (all zeros when empty)
     */
    public static GradeStatistics summarize(Collection<Student> students) {
        List<Double> grades = students.stream().map(Student::getGrade).toList();
        List<Double> filtered = Statistics.withoutOutliers(grades);
        return new GradeStatistics(
                grades.size(),
                Statistics.round2(Statistics.mean(grades)),
                Statistics.round2(Statistics.mean(filtered)),
                grades.size() - filtered.size(),
                Statistics.round2(Statistics.median(grades)),
                grades.stream().mapToDouble(Double::doubleValue).min().orElse(0.0),
                grades.stream().mapToDouble(Double::doubleValue).max().orElse(0.0),
                Statistics.round2(Statistics.standardDeviation(grades)),
                letterDistribution(students));
    }

    /**
     * Counts students per letter grade, in scale order (A first), including letters with zero students.
     *
     * @param students students
     * @return ordered map letter → count
     */
    public static Map<String, Long> letterDistribution(Collection<Student> students) {
        Map<GradeScale, Long> counts = students.stream()
                .collect(Collectors.groupingBy(s -> GradeScale.fromPercentage(s.getGrade()), Collectors.counting()));
        Map<String, Long> ordered = new LinkedHashMap<>();
        Arrays.stream(GradeScale.values()).forEach(g -> ordered.put(g.getLetter(), counts.getOrDefault(g, 0L)));
        return ordered;
    }

    /**
     * Histogram of grades in buckets of {@code bucketSize} points, labelled e.g. {@code "80-89"}.
     *
     * @param students   students
     * @param bucketSize width of each bucket (1 - 100)
     * @return ordered map label → count
     */
    public static Map<String, Integer> gradeHistogram(Collection<Student> students, int bucketSize) {
        int[] counts = Statistics.histogram(students.stream().map(Student::getGrade).toList(), bucketSize);
        Map<String, Integer> map = new LinkedHashMap<>();
        for (int i = 0; i < counts.length; i++) {
            int lo = i * bucketSize;
            int hi = Math.min(100, lo + bucketSize - 1);
            if (i == counts.length - 1) {
                hi = 100;
            }
            map.put(lo + "-" + hi, counts[i]);
        }
        return map;
    }

    /**
     * Average grade per course (students without courses are ignored), sorted by course code.
     *
     * @param students students
     * @return map course code → average grade
     */
    public static Map<String, Double> averageByCourse(Collection<Student> students) {
        return students.stream()
                .flatMap(s -> s.getCourses().stream().map(c -> Map.entry(c, s.getGrade())))
                .collect(Collectors.groupingBy(Map.Entry::getKey, TreeMap::new,
                        Collectors.collectingAndThen(Collectors.averagingDouble(Map.Entry::getValue), Statistics::round2)));
    }

    /**
     * Average grade per enrollment month, chronologically.
     *
     * @param students students
     * @return map month → average grade
     */
    public static Map<YearMonth, Double> averageByEnrollmentMonth(Collection<Student> students) {
        return averageBy(students, s -> YearMonth.from(s.getEnrollmentDate()));
    }

    /**
     * Average grade per enrollment year, chronologically.
     *
     * @param students students
     * @return map year → average grade
     */
    public static Map<Integer, Double> averageByEnrollmentYear(Collection<Student> students) {
        return averageBy(students, s -> s.getEnrollmentDate().getYear());
    }

    /**
     * Average grade grouped by a key, sorted by key.
     *
     * @param students students
     * @param key      grouping function
     * @param <K>      key type
     * @return key → average
     */
    private static <K extends Comparable<K>> Map<K, Double> averageBy(Collection<Student> students,
                                                                     Function<Student, K> key) {
        return students.stream().collect(Collectors.groupingBy(key, TreeMap::new,
                Collectors.collectingAndThen(Collectors.averagingDouble(Student::getGrade), Statistics::round2)));
    }
}
