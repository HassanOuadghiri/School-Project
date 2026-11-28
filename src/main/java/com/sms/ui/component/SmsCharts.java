package com.sms.ui.component;

import com.sms.domain.Student;
import com.sms.service.StudentAnalytics;
import org.jfree.chart.ChartFactory;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.CategoryAxis;
import org.jfree.chart.axis.CategoryLabelPositions;
import org.jfree.chart.axis.NumberAxis;
import org.jfree.chart.plot.CategoryPlot;
import org.jfree.chart.plot.PlotOrientation;
import org.jfree.chart.renderer.category.BarRenderer;
import org.jfree.chart.renderer.category.LineAndShapeRenderer;
import org.jfree.chart.renderer.category.StandardBarPainter;
import org.jfree.data.category.DefaultCategoryDataset;

import java.awt.BasicStroke;
import java.awt.Color;
import java.util.List;
import java.util.Map;

/**
 * Builds the JFreeChart charts shown in the "Charts" tab. Data comes from {@link StudentAnalytics}.
 */
public final class SmsCharts {

    /** Available charts. */
    public enum Kind {
        /** Number of students per 10-point grade band. */
        GRADE_DISTRIBUTION("Grade distribution"),
        /** Number of students per letter grade. */
        LETTER_GRADES("Letter grades"),
        /** Average grade per course. */
        AVERAGE_BY_COURSE("Average grade by course"),
        /** Average grade per enrollment year (trend over time). */
        AVERAGE_OVER_TIME("Average grade over time (by enrollment year)");

        /** Text shown in combo boxes. */
        private final String label;

        /**
         * Creates a chart kind.
         *
         * @param label text shown in the chart selector
         */
        Kind(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    /** Main chart colour. */
    private static final Color PRIMARY = new Color(0x1E88E5);
    /** Secondary chart colour. */
    private static final Color ACCENT = new Color(0x43A047);

    /** Utility class - not instantiable. */
    private SmsCharts() {
    }

    /**
     * Creates a chart.
     *
     * @param kind     which chart
     * @param students the data
     * @return the chart
     */
    public static JFreeChart create(Kind kind, List<Student> students) {
        return switch (kind) {
            case GRADE_DISTRIBUTION -> bar(kind.toString(), "Grade band", "Students",
                    toDataset("Students", StudentAnalytics.gradeHistogram(students, 10)), PRIMARY, true);
            case LETTER_GRADES -> bar(kind.toString(), "Letter", "Students",
                    toDataset("Students", StudentAnalytics.letterDistribution(students)), ACCENT, true);
            case AVERAGE_BY_COURSE -> {
                JFreeChart chart = bar(kind.toString(), "Course", "Average grade",
                        toDataset("Average", StudentAnalytics.averageByCourse(students)), PRIMARY, false);
                ((NumberAxis) chart.getCategoryPlot().getRangeAxis()).setRange(0, 100);
                yield chart;
            }
            case AVERAGE_OVER_TIME -> line(kind.toString(), toDataset("Average grade",
                    StudentAnalytics.averageByEnrollmentYear(students)));
        };
    }

    /**
     * Converts a map to a single-series dataset (keys become categories).
     *
     * @param series series name
     * @param data   ordered data
     * @return dataset
     */
    public static DefaultCategoryDataset toDataset(String series, Map<?, ? extends Number> data) {
        DefaultCategoryDataset ds = new DefaultCategoryDataset();
        data.forEach((k, v) -> ds.addValue(v, series, String.valueOf(k)));
        return ds;
    }

    /**
     * Creates a styled bar chart.
     *
     * @param title    chart title
     * @param x        domain axis label
     * @param y        range axis label
     * @param ds       data
     * @param color    bar colour
     * @param integers whether the range axis shows whole numbers only
     * @return the chart
     */
    private static JFreeChart bar(String title, String x, String y, DefaultCategoryDataset ds, Color color, boolean integers) {
        JFreeChart chart = ChartFactory.createBarChart(title, x, y, ds, PlotOrientation.VERTICAL, false, true, false);
        CategoryPlot plot = chart.getCategoryPlot();
        style(plot);
        BarRenderer r = (BarRenderer) plot.getRenderer();
        r.setBarPainter(new StandardBarPainter());
        r.setSeriesPaint(0, color);
        r.setShadowVisible(false);
        r.setMaximumBarWidth(0.12);
        if (integers) {
            plot.getRangeAxis().setStandardTickUnits(NumberAxis.createIntegerTickUnits());
        }
        CategoryAxis axis = plot.getDomainAxis();
        if (ds.getColumnCount() > 8) {
            axis.setCategoryLabelPositions(CategoryLabelPositions.UP_45);
        }
        return chart;
    }

    /**
     * Creates a styled line chart.
     *
     * @param title chart title
     * @param ds    data
     * @return the chart
     */
    private static JFreeChart line(String title, DefaultCategoryDataset ds) {
        JFreeChart chart = ChartFactory.createLineChart(title, "Enrollment year", "Average grade", ds,
                PlotOrientation.VERTICAL, false, true, false);
        CategoryPlot plot = chart.getCategoryPlot();
        style(plot);
        LineAndShapeRenderer r = (LineAndShapeRenderer) plot.getRenderer();
        r.setDefaultShapesVisible(true);
        r.setSeriesPaint(0, PRIMARY);
        r.setSeriesStroke(0, new BasicStroke(2.5f));
        ((NumberAxis) plot.getRangeAxis()).setRange(0, 100);
        return chart;
    }

    /**
     * Applies the common chart style.
     *
     * @param plot the plot
     */
    private static void style(CategoryPlot plot) {
        plot.setBackgroundPaint(Color.WHITE);
        plot.setRangeGridlinePaint(new Color(0xDDDDDD));
        plot.setOutlineVisible(false);
        plot.setNoDataMessage("No students to display");
    }
}
