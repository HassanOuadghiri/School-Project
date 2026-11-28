package com.sms.repository;

import java.time.LocalDate;

/**
 * One archived state of a student (row of {@code student_history}, written by triggers).
 *
 * @param studentID      the student
 * @param name           name at that time
 * @param age            age at that time
 * @param grade          grade at that time
 * @param enrollmentDate enrollment date at that time
 * @param version        version number of the archived state
 * @param changeType     {@code UPDATE} or {@code DELETE}
 * @param changedAt      timestamp of the change (UTC, SQLite format)
 */
public record HistoryEntry(String studentID, String name, int age, double grade, LocalDate enrollmentDate,
                           int version, String changeType, String changedAt) {
}
