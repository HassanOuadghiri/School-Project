package com.sms.domain;

/**
 * Standard 4.0 grade-point scale used to convert a percentage grade to a letter and GPA points.
 * Constants are ordered from best to worst so {@link #fromPercentage(double)} can scan them in order.
 */
public enum GradeScale {
    /** 93 - 100. */
    A("A", 93.0, 4.0),
    /** 90 - 92.99. */
    A_MINUS("A-", 90.0, 3.7),
    /** 87 - 89.99. */
    B_PLUS("B+", 87.0, 3.3),
    /** 83 - 86.99. */
    B("B", 83.0, 3.0),
    /** 80 - 82.99. */
    B_MINUS("B-", 80.0, 2.7),
    /** 77 - 79.99. */
    C_PLUS("C+", 77.0, 2.3),
    /** 73 - 76.99. */
    C("C", 73.0, 2.0),
    /** 70 - 72.99. */
    C_MINUS("C-", 70.0, 1.7),
    /** 67 - 69.99. */
    D_PLUS("D+", 67.0, 1.3),
    /** 60 - 66.99. */
    D("D", 60.0, 1.0),
    /** Below 60. */
    F("F", 0.0, 0.0);

    /** Letter shown to users. */
    private final String letter;
    /** Lowest percentage (inclusive) that earns this grade. */
    private final double minimumPercentage;
    /** Grade points on the 4.0 scale. */
    private final double points;

    /**
     * Creates a scale entry.
     *
     * @param letter            letter grade
     * @param minimumPercentage lowest percentage for the letter
     * @param points            grade points
     */
    GradeScale(String letter, double minimumPercentage, double points) {
        this.letter = letter;
        this.minimumPercentage = minimumPercentage;
        this.points = points;
    }

    /**
     * Finds the scale entry for a percentage.
     *
     * @param percentage a grade between 0 and 100
     * @return the matching scale entry ({@link #F} for anything below 60)
     */
    public static GradeScale fromPercentage(double percentage) {
        for (GradeScale g : values()) {
            if (percentage >= g.minimumPercentage) {
                return g;
            }
        }
        return F;
    }

    /**
     * Returns the letter, e.g. {@code "B+"}.
     *
     * @return the letter grade
     */
    public String getLetter() {
        return letter;
    }

    /**
     * Returns the minimum percentage for this letter.
     *
     * @return lower bound (inclusive)
     */
    public double getMinimumPercentage() {
        return minimumPercentage;
    }

    /**
     * Returns the grade points on the 4.0 scale.
     *
     * @return points between 0.0 and 4.0
     */
    public double getPoints() {
        return points;
    }
}
