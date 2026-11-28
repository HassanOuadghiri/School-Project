package com.sms.util;

import java.util.Arrays;
import java.util.Locale;

/**
 * Typo tolerant matching based on the (Damerau-)Levenshtein edit distance. Used by the search so that
 * "jonh" still finds "John Smith".
 */
public final class FuzzyMatcher {

    /** Utility class - not instantiable. */
    private FuzzyMatcher() {
    }

    /**
     * Computes the Damerau-Levenshtein distance (optimal string alignment variant): the minimum number
     * of insertions, deletions, substitutions and transpositions of two adjacent characters needed to
     * turn {@code a} into {@code b}. Counting a swap ("smiht" → "smith") as one edit matches how people
     * actually mistype. Uses three rows: O(|a|·|b|) time, O(|b|) space.
     *
     * @param a first string
     * @param b second string
     * @return the edit distance
     */
    public static int levenshtein(String a, String b) {
        int[] prev2 = new int[b.length() + 1];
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
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    curr[j] = Math.min(curr[j], prev2[j - 2] + 1); // transposition
                }
            }
            int[] tmp = prev2;
            prev2 = prev;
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
     * with word prefixes of the same length that start with the same letter (so "alexa" matches
     * "Alexander").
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
            // prefix comparison ("alexa" ~ "Alexander") only when the first letter agrees,
            // otherwise short queries match far too much ("deco" would match "Second")
            if (word.length() > q.length() && word.charAt(0) == q.charAt(0)) {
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

    /**
     * Lower-cases, trims and collapses whitespace.
     *
     * @param s text (may be {@code null})
     * @return normalised text, never {@code null}
     */
    private static String normalise(String s) {
        return s == null ? "" : String.join(" ", Arrays.asList(s.trim().toLowerCase(Locale.ROOT).split("\\s+")));
    }
}
