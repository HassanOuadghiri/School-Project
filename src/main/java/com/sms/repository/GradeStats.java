package com.sms.repository;

/**
 * Contents of the trigger-maintained {@code grade_stats} cache row.
 *
 * @param studentCount number of students
 * @param averageGrade average grade ({@code NaN} when there are no students)
 * @param minGrade     lowest grade ({@code NaN} when empty)
 * @param maxGrade     highest grade ({@code NaN} when empty)
 */
public record GradeStats(long studentCount, double averageGrade, double minGrade, double maxGrade) {

    /** Statistics of an empty table. */
    public static final GradeStats EMPTY = new GradeStats(0, Double.NaN, Double.NaN, Double.NaN);
}
