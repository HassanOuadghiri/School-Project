package com.sms.ui.view;

import com.sms.domain.Course;
import com.sms.domain.Student;
import com.sms.service.GradeStatistics;
import com.sms.ui.component.DatePicker;
import com.sms.ui.component.SmsCharts;
import com.sms.ui.controller.AverageFilter;
import org.jfree.chart.ChartPanel;

import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * "Statistics &amp; Charts" tab: filterable average (by course or enrollment date range) shown in a
 * dedicated label, summary statistics, and a JFreeChart chart that can be switched between
 * distribution, letter grades, per-course averages and the trend over time.
 */
public final class StatisticsPanel extends JPanel {

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;

    /** Filter mode selector. */
    private final JComboBox<AverageFilter.Mode> mode = new JComboBox<>(AverageFilter.Mode.values());
    /** Course codes offered by the course filter. */
    private final DefaultComboBoxModel<String> courseModel = new DefaultComboBoxModel<>();
    /** Course filter. */
    private final JComboBox<String> course = new JComboBox<>(courseModel);
    /** Start of the enrollment date range. */
    private final DatePicker from = new DatePicker(null, null);
    /** End of the enrollment date range. */
    private final DatePicker to = new DatePicker(null, null);
    /** "Calculate Average" button. */
    private final JButton calculate = new JButton("Calculate Average");
    /** Dedicated label showing the calculated average. */
    private final JLabel averageLabel = new JLabel("–", SwingConstants.CENTER);
    /** Median, min, max, standard deviation and letter distribution. */
    private final JLabel detailsLabel = new JLabel("Press \"Calculate Average\" to compute statistics.", SwingConstants.CENTER);
    /** Chart selector. */
    private final JComboBox<SmsCharts.Kind> chartKind = new JComboBox<>(SmsCharts.Kind.values());
    /** JFreeChart panel. */
    private final ChartPanel chartPanel;
    /** Students shown in the chart. */
    private transient List<Student> chartData = List.of();

    /**
     * Builds the panel.
     */
    public StatisticsPanel() {
        super(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        filters.add(new JLabel("Include:"));
        filters.add(mode);
        filters.add(new JLabel("Course:"));
        filters.add(course);
        filters.add(new JLabel("Enrolled from:"));
        filters.add(from);
        filters.add(new JLabel("to:"));
        filters.add(to);
        filters.add(calculate);
        mode.addActionListener(e -> updateFilterState());
        mode.setToolTipText("Compute the average for all students, one course or an enrollment period");
        calculate.setToolTipText("Average grade (outliers excluded) of the selected students");
        updateFilterState();

        averageLabel.setFont(averageLabel.getFont().deriveFont(Font.BOLD, 40f));
        averageLabel.setForeground(new Color(0x1565C0));
        JPanel result = new JPanel(new BorderLayout());
        result.setBorder(BorderFactory.createTitledBorder("Average grade"));
        result.add(averageLabel, BorderLayout.CENTER);
        result.add(detailsLabel, BorderLayout.SOUTH);

        JPanel north = new JPanel(new BorderLayout(4, 4));
        north.add(filters, BorderLayout.NORTH);
        north.add(result, BorderLayout.CENTER);

        chartPanel = new ChartPanel(SmsCharts.create(SmsCharts.Kind.GRADE_DISTRIBUTION, chartData));
        chartPanel.setMouseWheelEnabled(true);
        chartKind.addActionListener(e -> redrawChart());
        JPanel chartBox = new JPanel(new BorderLayout(4, 4));
        chartBox.setBorder(BorderFactory.createTitledBorder("Charts"));
        JPanel chartTop = new JPanel(new FlowLayout(FlowLayout.LEFT));
        chartTop.add(new JLabel("Chart:"));
        chartTop.add(chartKind);
        chartBox.add(chartTop, BorderLayout.NORTH);
        chartBox.add(chartPanel, BorderLayout.CENTER);

        add(north, BorderLayout.NORTH);
        add(chartBox, BorderLayout.CENTER);
    }

    /** Enables only the filter controls relevant for the selected mode. */
    private void updateFilterState() {
        AverageFilter.Mode m = (AverageFilter.Mode) mode.getSelectedItem();
        course.setEnabled(m == AverageFilter.Mode.COURSE);
        from.setEnabled(m == AverageFilter.Mode.DATE_RANGE);
        to.setEnabled(m == AverageFilter.Mode.DATE_RANGE);
    }

    /**
     * Registers the "Calculate Average" action; the filter is built from the controls.
     *
     * @param action receives the filter
     */
    public void onCalculate(Consumer<AverageFilter> action) {
        calculate.addActionListener(e -> {
            try {
                action.accept(currentFilter());
            } catch (IllegalArgumentException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Invalid filter", JOptionPane.WARNING_MESSAGE);
            }
        });
    }

    /**
     * Builds the filter from the controls.
     *
     * @return the filter
     * @throws IllegalArgumentException if the controls are inconsistent
     */
    public AverageFilter currentFilter() {
        AverageFilter.Mode m = (AverageFilter.Mode) mode.getSelectedItem();
        if (m == AverageFilter.Mode.DATE_RANGE && (!from.isInputValid() || !to.isInputValid())) {
            throw new IllegalArgumentException("Enter dates as yyyy-MM-dd");
        }
        return new AverageFilter(m, (String) course.getSelectedItem(), from.getDate().orElse(null), to.getDate().orElse(null));
    }

    /**
     * Triggers the calculate button programmatically.
     */
    public void clickCalculate() {
        calculate.doClick();
    }

    /**
     * Shows a calculated average.
     *
     * @param average outlier-filtered average
     * @param s       statistics
     * @param filter  used filter
     */
    public void showAverage(double average, GradeStatistics s, AverageFilter filter) {
        if (s.count() == 0) {
            averageLabel.setText("–");
            detailsLabel.setText("No students match " + filter.describe() + ".");
            return;
        }
        averageLabel.setText(String.format(Locale.ROOT, "%.2f", average));
        String letters = s.letterDistribution().entrySet().stream()
                .filter(e -> e.getValue() > 0)
                .map(e -> e.getKey() + ": " + e.getValue())
                .collect(Collectors.joining("  "));
        detailsLabel.setText(String.format(Locale.ROOT,
                "<html><center>%s · %d student(s) · median %.2f · min %.2f · max %.2f · std. dev. %.2f"
                        + "%s<br>%s</center></html>",
                filter.describe(), s.count(), s.median(), s.min(), s.max(), s.standardDeviation(),
                s.outliersExcluded() > 0 ? " · " + s.outliersExcluded() + " outlier(s) excluded (raw mean "
                        + String.format(Locale.ROOT, "%.2f", s.mean()) + ")" : "",
                letters));
    }

    /**
     * Replaces the course choices.
     *
     * @param courses all courses
     */
    public void setCourses(List<Course> courses) {
        Object selected = course.getSelectedItem();
        courseModel.removeAllElements();
        courses.forEach(c -> courseModel.addElement(c.courseCode()));
        if (selected != null) {
            course.setSelectedItem(selected);
        }
    }

    /**
     * Updates the chart data and redraws.
     *
     * @param students all students
     */
    public void setChartData(List<Student> students) {
        this.chartData = List.copyOf(students);
        redrawChart();
    }

    /** Recreates the chart for the selected kind. */
    private void redrawChart() {
        chartPanel.setChart(SmsCharts.create((SmsCharts.Kind) chartKind.getSelectedItem(), chartData));
    }
}
