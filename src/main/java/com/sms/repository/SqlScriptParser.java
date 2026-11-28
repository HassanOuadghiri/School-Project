package com.sms.repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Splits an SQL script into individual statements.
 *
 * <p>Handles {@code --} line comments, {@code /* *}{@code /} block comments, quoted strings and
 * {@code CREATE TRIGGER ... BEGIN ... END;} blocks whose bodies contain semicolons.</p>
 */
public final class SqlScriptParser {

    /** Utility class - not instantiable. */
    private SqlScriptParser() {
    }

    /**
     * Parses a script.
     *
     * @param script the SQL text
     * @return the statements without trailing semicolons, comments removed, in order
     */
    public static List<String> split(String script) {
        List<String> statements = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int depth = 0; // BEGIN ... END nesting inside triggers
        int i = 0;
        int n = script.length();
        while (i < n) {
            char c = script.charAt(i);
            // line comment
            if (c == '-' && i + 1 < n && script.charAt(i + 1) == '-') {
                while (i < n && script.charAt(i) != '\n') {
                    i++;
                }
                continue;
            }
            // block comment
            if (c == '/' && i + 1 < n && script.charAt(i + 1) == '*') {
                int end = script.indexOf("*/", i + 2);
                i = end < 0 ? n : end + 2;
                continue;
            }
            // quoted string or identifier
            if (c == '\'' || c == '"') {
                int j = i + 1;
                while (j < n) {
                    if (script.charAt(j) == c) {
                        if (j + 1 < n && script.charAt(j + 1) == c) {
                            j += 2; // escaped quote
                            continue;
                        }
                        break;
                    }
                    j++;
                }
                current.append(script, i, Math.min(j + 1, n));
                i = j + 1;
                continue;
            }
            if (Character.isLetter(c)) {
                int j = i;
                while (j < n && (Character.isLetterOrDigit(script.charAt(j)) || script.charAt(j) == '_')) {
                    j++;
                }
                String word = script.substring(i, j).toUpperCase(Locale.ROOT);
                if (word.equals("BEGIN") && isTriggerStatement(current)) {
                    depth++;
                } else if (word.equals("END") && depth > 0) {
                    depth--;
                }
                current.append(script, i, j);
                i = j;
                continue;
            }
            if (c == ';' && depth == 0) {
                addIfNotBlank(statements, current);
                current.setLength(0);
                i++;
                continue;
            }
            current.append(c);
            i++;
        }
        addIfNotBlank(statements, current);
        return statements;
    }

    /**
     * Tells whether the statement being read is a CREATE TRIGGER.
     *
     * @param sb statement text so far
     * @return {@code true} for triggers
     */
    private static boolean isTriggerStatement(StringBuilder sb) {
        return sb.toString().toUpperCase(Locale.ROOT).replaceAll("\\s+", " ").trim().startsWith("CREATE TRIGGER");
    }

    /**
     * Adds the trimmed statement unless it is empty.
     *
     * @param statements result list
     * @param sb         statement text
     */
    private static void addIfNotBlank(List<String> statements, StringBuilder sb) {
        String s = sb.toString().trim();
        if (!s.isEmpty()) {
            statements.add(s);
        }
    }
}
