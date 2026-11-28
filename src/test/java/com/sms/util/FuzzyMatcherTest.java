package com.sms.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FuzzyMatcherTest {

    @Test
    void levenshtein() {
        assertEquals(0, FuzzyMatcher.levenshtein("abc", "abc"));
        assertEquals(3, FuzzyMatcher.levenshtein("", "abc"));
        assertEquals(3, FuzzyMatcher.levenshtein("kitten", "sitting"));
        assertEquals(1, FuzzyMatcher.levenshtein("jonh", "john"), "transposition counts once");
        assertEquals(3, FuzzyMatcher.levenshtein("ca", "abc"), "OSA variant: a substring is edited at most once");
    }

    @Test
    void allowedDistanceGrowsWithLength() {
        assertEquals(0, FuzzyMatcher.allowedDistance(3));
        assertEquals(1, FuzzyMatcher.allowedDistance(4));
        assertEquals(2, FuzzyMatcher.allowedDistance(8));
        assertEquals(3, FuzzyMatcher.allowedDistance(40));
    }

    @Test
    void matchesWithTyposAndPrefixes() {
        assertTrue(FuzzyMatcher.matches("jonh", "John Smith"));
        assertTrue(FuzzyMatcher.matches("smiht", "John Smith"));
        assertTrue(FuzzyMatcher.matches("alexa", "Alexander Grey"));
        assertTrue(FuzzyMatcher.matches("ohn sm", "John Smith"));
        assertFalse(FuzzyMatcher.matches("xyz", "John Smith"));
        assertFalse(FuzzyMatcher.matches("deco", "Second Person"), "prefix match needs the same first letter");
        assertFalse(FuzzyMatcher.matches("zzzzzz", "John Smith"));
        assertFalse(FuzzyMatcher.matches("  ", "John"));
        assertFalse(FuzzyMatcher.matches(null, "John"));
    }

    @Test
    void similarityRanksCloserMatchesHigher() {
        assertEquals(1.0, FuzzyMatcher.similarity("john", "John Smith"));
        assertTrue(FuzzyMatcher.similarity("jonh", "John") > FuzzyMatcher.similarity("jxxh", "John"));
        assertEquals(0.0, FuzzyMatcher.similarity("john", ""));
        assertEquals(Integer.MAX_VALUE, FuzzyMatcher.bestDistance("", "x"));
    }
}
