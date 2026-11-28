package com.sms.util;

import java.util.Arrays;
import java.util.List;
import java.util.stream.DoubleStream;

/**
 * Descriptive statistics helpers implemented with {@link DoubleStream}s.
 */
public final class Statistics {

    /** Outlier detection needs at least this many values to be meaningful. */
    public static final int MIN_VALUES_FOR_OUTLIER_DETECTION = 4;
    /** Tukey's fence factor. */
    public static final double IQR_FACTOR = 1.5;

    /** Utility class - not instantiable. */
    private Statistics() {
    }

    /**
     * Arithmetic mean.
     *
     * @param values values
     * @return mean, or {@code 0.0} for an empty list
     */
    public static double mean(List<Double> values) {
        return values.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
    }

    /**
     * Median.
     *
     * @param values values
     * @return median, or {@code 0.0} for an empty list
     */
    public static double median(List<Double> values) {
        return percentile(values, 50);
    }

    /**
     * Percentile using linear interpolation between closest ranks.
     *
     * @param values values
     * @param p      percentile between 0 and 100
     * @return the percentile, {@code 0.0} for an empty list
     */
    public static double percentile(List<Double> values, double p) {
        if (values.isEmpty()) {
            return 0.0;
        }
        double[] sorted = values.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        double rank = p / 100.0 * (sorted.length - 1);
        int lo = (int) Math.floor(rank);
        int hi = (int) Math.ceil(rank);
        return sorted[lo] + (sorted[hi] - sorted[lo]) * (rank - lo);
    }

    /**
     * Population standard deviation.
     *
     * @param values values
     * @return standard deviation, {@code 0.0} for fewer than two values
     */
    public static double standardDeviation(List<Double> values) {
        if (values.size() < 2) {
            return 0.0;
        }
        double m = mean(values);
        return Math.sqrt(values.stream().mapToDouble(v -> (v - m) * (v - m)).average().orElse(0.0));
    }

    /**
     * Removes anomalous values using Tukey's fences (outside [Q1 − 1.5·IQR, Q3 + 1.5·IQR]).
     * Lists with fewer than {@value #MIN_VALUES_FOR_OUTLIER_DETECTION} values are returned unchanged.
     *
     * @param values values
     * @return the values without outliers (original order)
     */
    public static List<Double> withoutOutliers(List<Double> values) {
        if (values.size() < MIN_VALUES_FOR_OUTLIER_DETECTION) {
            return List.copyOf(values);
        }
        double q1 = percentile(values, 25);
        double q3 = percentile(values, 75);
        double iqr = q3 - q1;
        double low = q1 - IQR_FACTOR * iqr;
        double high = q3 + IQR_FACTOR * iqr;
        return values.stream().filter(v -> v >= low && v <= high).toList();
    }

    /**
     * Counts values per bucket of equal width over [0, 100].
     *
     * @param values     values between 0 and 100
     * @param bucketSize width of a bucket (e.g. 10)
     * @return counts; the last bucket includes 100
     */
    public static int[] histogram(List<Double> values, int bucketSize) {
        if (bucketSize <= 0 || bucketSize > 100) {
            throw new IllegalArgumentException("bucketSize must be between 1 and 100");
        }
        int buckets = (int) Math.ceil(100.0 / bucketSize);
        int[] counts = new int[buckets];
        values.forEach(v -> counts[Math.min(buckets - 1, (int) (v / bucketSize))]++);
        return counts;
    }

    /**
     * Rounds to two decimals (HALF_UP).
     *
     * @param value value
     * @return rounded value
     */
    public static double round2(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return value;
        }
        return java.math.BigDecimal.valueOf(value).setScale(2, java.math.RoundingMode.HALF_UP).doubleValue();
    }

    /**
     * Convenience overload.
     *
     * @param values values
     * @return mean or 0.0
     */
    public static double mean(double... values) {
        return Arrays.stream(values).average().orElse(0.0);
    }
}
