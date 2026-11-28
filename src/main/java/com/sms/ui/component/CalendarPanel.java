package com.sms.ui.component;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.GridLayout;
import java.awt.Insets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Month view used by {@link DatePicker}: a 7×6 grid of day buttons with previous/next month and
 * year navigation. Days after {@code maxDate} are disabled.
 */
public final class CalendarPanel extends JPanel {

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;

    /** Shows the displayed month and year. */
    private final JLabel title = new JLabel("", SwingConstants.CENTER);
    /** Grid holding the weekday headers and day buttons. */
    private final JPanel grid = new JPanel(new GridLayout(0, 7, 2, 2));
    /** Callback receiving the picked date. */
    private final transient Consumer<LocalDate> onSelect;
    /** Latest selectable date, {@code null} for no limit. */
    private final LocalDate maxDate;
    /** Month currently displayed. */
    private YearMonth month;
    /** Currently selected date (highlighted). */
    private LocalDate selected;

    /**
     * Creates the calendar.
     *
     * @param initial  initially shown/selected date (today if {@code null})
     * @param maxDate  last selectable date ({@code null} = unlimited)
     * @param onSelect called with the picked date
     */
    public CalendarPanel(LocalDate initial, LocalDate maxDate, Consumer<LocalDate> onSelect) {
        super(new BorderLayout(4, 4));
        this.onSelect = onSelect;
        this.maxDate = maxDate;
        this.selected = initial;
        this.month = YearMonth.from(initial == null ? LocalDate.now() : initial);

        JPanel header = new JPanel(new BorderLayout());
        JPanel left = new JPanel(new GridLayout(1, 2));
        left.add(navButton("«", "Previous year", () -> showMonth(month.minusYears(1))));
        left.add(navButton("‹", "Previous month", () -> showMonth(month.minusMonths(1))));
        JPanel right = new JPanel(new GridLayout(1, 2));
        right.add(navButton("›", "Next month", () -> showMonth(month.plusMonths(1))));
        right.add(navButton("»", "Next year", () -> showMonth(month.plusYears(1))));
        header.add(left, BorderLayout.WEST);
        header.add(title, BorderLayout.CENTER);
        header.add(right, BorderLayout.EAST);
        add(header, BorderLayout.NORTH);
        add(grid, BorderLayout.CENTER);
        JButton today = new JButton("Today");
        today.addActionListener(e -> pick(LocalDate.now()));
        add(today, BorderLayout.SOUTH);
        setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
        showMonth(month);
    }

    /**
     * Creates a small navigation button.
     *
     * @param text    button text
     * @param tooltip tooltip
     * @param action  click action
     * @return the button
     */
    private JButton navButton(String text, String tooltip, Runnable action) {
        JButton b = new JButton(text);
        b.setToolTipText(tooltip);
        b.setMargin(new Insets(1, 4, 1, 4));
        b.addActionListener(e -> action.run());
        return b;
    }

    /**
     * Displays a month.
     *
     * @param ym the month
     */
    public void showMonth(YearMonth ym) {
        month = ym;
        title.setText(ym.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + ym.getYear());
        grid.removeAll();
        for (DayOfWeek d : DayOfWeek.values()) {
            JLabel l = new JLabel(d.getDisplayName(TextStyle.SHORT, Locale.ENGLISH), SwingConstants.CENTER);
            l.setForeground(Color.GRAY);
            grid.add(l);
        }
        int offset = ym.atDay(1).getDayOfWeek().getValue() - 1; // Monday first
        for (int i = 0; i < offset; i++) {
            grid.add(new JLabel());
        }
        for (int day = 1; day <= ym.lengthOfMonth(); day++) {
            LocalDate date = ym.atDay(day);
            JButton b = new JButton(String.valueOf(day));
            b.setMargin(new Insets(1, 1, 1, 1));
            b.setEnabled(maxDate == null || !date.isAfter(maxDate));
            if (date.equals(selected)) {
                b.setFont(b.getFont().deriveFont(java.awt.Font.BOLD));
                b.setForeground(new Color(0x1565C0));
            }
            b.addActionListener(e -> pick(date));
            grid.add(b);
        }
        grid.revalidate();
        grid.repaint();
    }

    /**
     * Selects a date (if allowed) and notifies the callback.
     *
     * @param date the date
     * @return {@code true} if the date was accepted
     */
    public boolean pick(LocalDate date) {
        if (maxDate != null && date.isAfter(maxDate)) {
            return false;
        }
        selected = date;
        showMonth(YearMonth.from(date));
        onSelect.accept(date);
        return true;
    }

    /**
     * Returns the displayed month.
     *
     * @return the displayed month
     */
    public YearMonth getMonth() {
        return month;
    }

    /**
     * Returns the selected date (may be {@code null}).
     *
     * @return the selected date (may be {@code null})
     */
    public LocalDate getSelected() {
        return selected;
    }
}
