package com.sms.service;

import java.util.List;

/**
 * Outcome of a CSV import.
 *
 * @param inserted number of new students
 * @param updated  number of overwritten students
 * @param skipped  number of rows skipped (invalid or conflicting)
 * @param errors   description of every skipped row
 */
public record ImportResult(int inserted, int updated, int skipped, List<RowError> errors) {

    /**
     * A problem with one CSV row.
     *
     * @param lineNumber 1-based line in the file
     * @param message    what was wrong
     */
    public record RowError(int lineNumber, String message) {
        @Override
        public String toString() {
            return "Line " + lineNumber + ": " + message;
        }
    }

    /**
     * Copies the error list.
     */
    public ImportResult {
        errors = List.copyOf(errors);
    }

    /**
     * Rows that changed the database.
     *
     * @return inserted + updated
     */
    public int totalImported() {
        return inserted + updated;
    }

    /**
     * One line summary for status bars and logs.
     *
     * @return summary text
     */
    public String summary() {
        return inserted + " added, " + updated + " updated, " + skipped + " skipped";
    }
}
