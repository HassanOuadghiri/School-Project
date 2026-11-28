package com.sms.util;

import java.util.Arrays;
import java.util.Locale;

/**
 * Typo tolerant matching based on the Levenshtein edit distance. Used by the search so that
 * "jonh" still finds "John Smith".
 */
public final class FuzzyMatcher {

    private FuzzyMatcher() {
    }

    /**
     * Computes the Levenshtein distance (insertions, deletions, substitutions) between two strings.
     * Uses two rows of memory: O(|a|·|b|) time, O(|b|) space.
     *
     * @param a first string
     * @param b second string
     * @return the edit distance
     */
    public static int levenshtein(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] curr = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            curr[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                curr[j] = Math.min(Math.min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] tmp = prev;
            prev = curr;
            curr = tmp;
        }
        return prev[b.length()];
    }

    /**
     * Number of typos tolerated for a query of the given length: 0 below 4 characters,
     * then one per 4 characters (max 3).
     *
     * @param length query length
     * @return allowed distance
     */
    public static int allowedDistance(int length) {
        if (length < 4) {
            return 0;
        }
        return Math.min(3, length / 4);
    }

    /**
     * Best (smallest) distance between the query and any word of the text, also comparing the query
     * with word prefixes of the same length (so "alexa" matches "Alexander").
     *
     * @param query search text
     * @param text  text to search in (e.g. a full name)
     * @return smallest distance found
     */
    public static int bestDistance(String query, String text) {
        String q = normalise(query);
        String t = normalise(text);
        if (q.isEmpty() || t.isEmpty()) {
            return Integer.MAX_VALUE;
        }
        int best = levenshtein(q, t);
        for (String word : t.split("[ -]+")) {
            best = Math.min(best, levenshtein(q, word));
            if (word.length() > q.length()) {
                best = Math.min(best, levenshtein(q, word.substring(0, q.length())));
            }
        }
        return best;
    }

    /**
     * Tells whether the text matches the query within the allowed number of typos.
     *
     * @param query search text
     * @param text  candidate text
     * @return {@code true} on a fuzzy match
     */
    public static boolean matches(String query, String text) {
        String q = normalise(query);
        if (q.isEmpty()) {
            return false;
        }
        if (normalise(text).contains(q)) {
            return true;
        }
        int allowed = allowedDistance(q.length());
        return allowed > 0 && bestDistance(q, text) <= allowed;
    }

    /**
     * Similarity score in [0, 1] (1 = identical), useful for ranking results.
     *
     * @param query search text
     * @param text  candidate text
     * @return similarity
     */
    public static double similarity(String query, String text) {
        String q = normalise(query);
        int d = bestDistance(q, text);
        if (d == Integer.MAX_VALUE) {
            return 0;
        }
        return Math.max(0, 1.0 - (double) d / Math.max(1, q.length()));
    }

    private static String normalise(String s) {
        return s == null ? "" : String.join(" ", Arrays.asList(s.trim().toLowerCase(Locale.ROOT).split("\\s+")));
    }
}
