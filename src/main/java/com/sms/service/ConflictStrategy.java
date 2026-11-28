package com.sms.service;

/**
 * What the CSV import does when a row's student ID already exists in the database.
 */
public enum ConflictStrategy {
    /** Keep the stored student, skip the row (reported in the result). */
    SKIP,
    /** Replace the stored student with the row's data. */
    OVERWRITE,
    /** Abort the whole import; nothing is written (transaction rollback). */
    FAIL
}
