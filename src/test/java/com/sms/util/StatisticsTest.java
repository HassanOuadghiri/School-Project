package com.sms.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StatisticsTest {

    @Test
    void basicMeasures() {
        List<Double> v = List.of(10.0, 20.0, 30.0, 40.0);
        assertEquals(25.0, Statistics.mean(v));
        assertEquals(25.0, Statistics.median(v));
        assertEquals(10.0, Statistics.percentile(v, 0));
        assertEquals(40.0, Statistics.percentile(v, 100));
        assertEquals(11.18, Statistics.round2(Statistics.standardDeviation(v)));
        assertEquals(2.0, Statistics.mean(1.0, 3.0));
    }

    @Test
    void emptyAndSingleInputs() {
        assertEquals(0.0, Statistics.mean(List.of()));
        assertEquals(0.0, Statistics.median(List.of()));
        assertEquals(0.0, Statistics.standardDeviation(List.of(5.0)));
        assertEquals(0.0, Statistics.mean());
    }

    @Test
    void outliersAreRemoved() {
        List<Double> grades = List.of(80.0, 82.0, 85.0, 79.0, 81.0, 2.0);
        List<Double> filtered = Statistics.withoutOutliers(grades);
        assertFalse(filtered.contains(2.0));
        assertEquals(5, filtered.size());
        assertEquals(List.of(1.0, 100.0, 50.0), Statistics.withoutOutliers(List.of(1.0, 100.0, 50.0)), "too few values");
    }

    @Test
    void histogram() {
        int[] h = Statistics.histogram(List.of(0.0, 9.99, 10.0, 99.0, 100.0), 10);
        assertEquals(10, h.length);
        assertEquals(2, h[0]);
        assertEquals(1, h[1]);
        assertEquals(2, h[9]);
        assertThrows(IllegalArgumentException.class, () -> Statistics.histogram(List.of(), 0));
        assertThrows(IllegalArgumentException.class, () -> Statistics.histogram(List.of(), 101));
    }

    @Test
    void rounding() {
        assertEquals(2.35, Statistics.round2(2.345));
        assertTrue(Double.isNaN(Statistics.round2(Double.NaN)));
    }
}
