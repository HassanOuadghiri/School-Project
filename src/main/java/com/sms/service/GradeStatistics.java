package com.sms.service;

import java.util.Map;

/**
 * Summary of the grades of a set of students.
 *
 * @param count              number of students
 * @param mean               mean of all grades
 * @param filteredMean       mean after removing outliers (see {@link com.sms.util.Statistics#withoutOutliers})
 * @param outliersExcluded   number of grades considered outliers
 * @param median             median grade
 * @param min                lowest grade
 * @param max                highest grade
 * @param standardDeviation  population standard deviation
 * @param letterDistribution number of students per letter grade, best letter first
 */
public record GradeStatistics(int count, double mean, double filteredMean, int outliersExcluded, double median,
                              double min, double max, double standardDeviation,
                              Map<String, Long> letterDistribution) {

    /**
     * Copies the distribution map, keeping its order.
     */
    public GradeStatistics {
        letterDistribution = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(letterDistribution));
    }
}
