package com.sms.ui.component;

import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.Color;
import java.awt.Component;
import java.util.Locale;

/**
 * Renders grades right-aligned with two decimals and a background colour per band:
 * green (≥ 90), blue (≥ 75), amber (≥ 60) and red (&lt; 60). Selected rows keep the selection colour.
 */
public final class GradeCellRenderer extends DefaultTableCellRenderer {

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;

    /** Excellent (≥ 90). */
    public static final Color EXCELLENT = new Color(0xC8E6C9);
    /** Good (≥ 75). */
    public static final Color GOOD = new Color(0xBBDEFB);
    /** Pass (≥ 60). */
    public static final Color PASS = new Color(0xFFE0B2);
    /** Fail (&lt; 60). */
    public static final Color FAIL = new Color(0xFFCDD2);

    /**
     * Creates the renderer.
     */
    public GradeCellRenderer() {
        setHorizontalAlignment(SwingConstants.RIGHT);
    }

    /**
     * Returns the band colour for a grade.
     *
     * @param grade the grade
     * @return background colour
     */
    public static Color colorFor(double grade) {
        if (grade >= 90) {
            return EXCELLENT;
        }
        if (grade >= 75) {
            return GOOD;
        }
        if (grade >= 60) {
            return PASS;
        }
        return FAIL;
    }

    @Override
    public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                   boolean hasFocus, int row, int column) {
        Object text = value instanceof Number n ? String.format(Locale.ROOT, "%.2f", n.doubleValue()) : value;
        Component c = super.getTableCellRendererComponent(table, text, isSelected, hasFocus, row, column);
        if (!isSelected && value instanceof Number n) {
            c.setBackground(colorFor(n.doubleValue()));
            c.setForeground(Color.BLACK);
        }
        if (value instanceof Number n) {
            setToolTipText(com.sms.domain.GradeScale.fromPercentage(n.doubleValue()).getLetter() + " grade");
        }
        return c;
    }
}
