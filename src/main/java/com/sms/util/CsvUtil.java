package com.sms.util;

import com.sms.exception.CsvException;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Minimal RFC 4180 CSV reader/writer: comma separated, fields containing a comma, quote or line
 * break are wrapped in double quotes and embedded quotes are doubled. Quoted fields may span lines.
 */
public final class CsvUtil {

    /** Utility class - not instantiable. */
    private CsvUtil() {
    }

    /**
     * A parsed record with the line number on which it started (for error messages).
     *
     * @param lineNumber 1-based line number
     * @param fields     field values
     */
    public record CsvRecord(int lineNumber, List<String> fields) {
    }

    /**
     * Parses CSV text into records. Empty lines are skipped.
     *
     * @param text the whole file content
     * @return the records in order
     * @throws CsvException if a quoted field is not closed
     */
    public static List<CsvRecord> parse(String text) {
        List<CsvRecord> records = new ArrayList<>();
        List<String> fields = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;
        boolean fieldStarted = false;
        int line = 1;
        int recordStart = 1;
        int n = text.length();
        for (int i = 0; i < n; i++) {
            char c = text.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < n && text.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    if (c == '\n') {
                        line++;
                    }
                    field.append(c);
                }
                continue;
            }
            switch (c) {
                case '"' -> {
                    inQuotes = true;
                    fieldStarted = true;
                }
                case ',' -> {
                    fields.add(field.toString());
                    field.setLength(0);
                    fieldStarted = true;
                }
                case '\r' -> {
                    // ignored, handled by \n
                }
                case '\n' -> {
                    endRecord(records, fields, field, fieldStarted, recordStart);
                    fields = new ArrayList<>();
                    fieldStarted = false;
                    line++;
                    recordStart = line;
                }
                default -> {
                    field.append(c);
                    fieldStarted = true;
                }
            }
        }
        if (inQuotes) {
            throw new CsvException("Unterminated quoted field", recordStart, null);
        }
        endRecord(records, fields, field, fieldStarted, recordStart);
        return records;
    }

    /**
     * Finishes the current record and adds it unless the line was empty.
     *
     * @param records     collected records
     * @param fields      fields of the current record
     * @param field       the field being built
     * @param fieldStarted whether any field content was seen on this line
     * @param lineNumber  line where the record started
     */
    private static void endRecord(List<CsvRecord> records, List<String> fields, StringBuilder field,
                                  boolean fieldStarted, int lineNumber) {
        if (fieldStarted || !fields.isEmpty()) {
            fields.add(field.toString());
            records.add(new CsvRecord(lineNumber, List.copyOf(fields)));
        }
        field.setLength(0);
    }

    /**
     * Formats one record (without line terminator).
     *
     * @param values field values ({@code null} becomes an empty field)
     * @return the CSV line
     */
    public static String formatRecord(List<?> values) {
        return values.stream().map(v -> escape(v == null ? "" : v.toString())).collect(Collectors.joining(","));
    }

    /**
     * Quotes a field if necessary. Values starting with {@code = + - @} are prefixed with a quote
     * character to prevent spreadsheet formula injection when the file is opened in Excel.
     *
     * @param value raw value
     * @return escaped value
     */
    public static String escape(String value) {
        String v = value;
        if (!v.isEmpty() && "=+@".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v;
        }
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}
