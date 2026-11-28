package com.sms.ui.component;

import com.sms.domain.Student;
import com.sms.service.SampleDataSeeder;
import org.jfree.chart.JFreeChart;
import org.jfree.data.category.CategoryDataset;
import org.junit.jupiter.api.Test;

import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.text.AbstractDocument;
import javax.swing.text.BadLocationException;
import javax.swing.text.PlainDocument;
import java.awt.Component;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import java.util.logging.LogRecord;

import static org.junit.jupiter.api.Assertions.*;

class ComponentsTest {

    private static String type(javax.swing.text.DocumentFilter filter, String... inserts) throws BadLocationException {
        PlainDocument doc = new PlainDocument();
        doc.setDocumentFilter(filter);
        for (String s : inserts) {
            doc.insertString(doc.getLength(), s, null);
        }
        return doc.getText(0, doc.getLength());
    }

    @Test
    void documentFiltersBlockInvalidCharacters() throws BadLocationException {
        assertEquals("Anne-Marie Smth", type(InputFilters.nameFilter(), "Anne-Marie", " Sm1th!"), "digit and ! are dropped");
        assertEquals("ABC123", type(InputFilters.studentIdFilter(), "abc-1", "2 3"));
        assertEquals("MATH-201", type(InputFilters.courseCodeFilter(), "math-201"));
        assertEquals(36, type(InputFilters.studentIdFilter(), "A".repeat(50)).length());
        InputFilters.CharacterFilter f = new InputFilters.CharacterFilter(Character::isDigit, false, 3);
        assertEquals("", f.clean(null));
        PlainDocument doc = new PlainDocument();
        doc.setDocumentFilter(f);
        doc.insertString(0, "12", null);
        doc.replace(0, 1, "x9", null);
        assertEquals("92", doc.getText(0, doc.getLength()));
        doc.replace(0, 2, null, null);
        assertEquals("", doc.getText(0, doc.getLength()));
    }

    @Test
    void fieldValidatorShowsErrorBorder() throws BadLocationException {
        JTextField field = new JTextField();
        FieldValidator v = FieldValidator.attach(field, t -> t.length() >= 2, "hint", "error");
        assertEquals("hint", field.getToolTipText());
        field.setText("x");
        assertFalse(v.isValid());
        assertEquals("error", field.getToolTipText());
        field.setText("xy");
        assertTrue(v.isValid());
        assertEquals("hint", field.getToolTipText());
        assertTrue(field.getInputVerifier().verify(field));
        assertTrue(field.getInputVerifier().shouldYieldFocus(field, null));
        v.markInvalid();
        assertEquals("error", field.getToolTipText());
        v.reset();
        assertEquals("hint", field.getToolTipText());
        ((AbstractDocument) field.getDocument()).replace(0, 2, "", null);
        assertFalse(v.update());
    }

    @Test
    void datePickerParsesAndValidates() {
        LocalDate today = LocalDate.now();
        DatePicker picker = new DatePicker(LocalDate.of(2024, 1, 15), today);
        assertEquals(LocalDate.of(2024, 1, 15), picker.getDate().orElseThrow());
        AtomicReference<LocalDate> seen = new AtomicReference<>();
        picker.addDateListener(seen::set);
        picker.setDate(LocalDate.of(2023, 5, 1));
        assertEquals(LocalDate.of(2023, 5, 1), seen.get());
        picker.getTextField().setText("2023-02-30");
        assertFalse(picker.isInputValid());
        assertTrue(picker.getDate().isEmpty());
        picker.getTextField().setText(today.plusDays(1).toString());
        assertTrue(picker.parse(picker.getTextField().getText()).isEmpty(), "after max date");
        picker.setDate(null);
        assertTrue(picker.isInputValid());
        assertTrue(picker.getDate().isEmpty());
        picker.markInvalid();
        picker.setEnabled(false);
        assertFalse(picker.getTextField().isEnabled());
    }

    @Test
    void calendarNavigationAndSelection() {
        List<LocalDate> picked = new ArrayList<>();
        LocalDate max = LocalDate.of(2024, 3, 10);
        CalendarPanel cal = new CalendarPanel(LocalDate.of(2024, 3, 5), max, picked::add);
        assertEquals(YearMonth.of(2024, 3), cal.getMonth());
        assertTrue(cal.pick(LocalDate.of(2024, 2, 29)));
        assertEquals(YearMonth.of(2024, 2), cal.getMonth());
        assertFalse(cal.pick(LocalDate.of(2024, 3, 11)));
        assertEquals(List.of(LocalDate.of(2024, 2, 29)), picked);
        assertEquals(LocalDate.of(2024, 2, 29), cal.getSelected());
        cal.showMonth(YearMonth.of(2023, 12));
        assertEquals(YearMonth.of(2023, 12), cal.getMonth());
        CalendarPanel open = new CalendarPanel(null, null, picked::add);
        assertEquals(YearMonth.now(), open.getMonth());
        assertTrue(open.pick(LocalDate.of(2999, 1, 1)));
        // click every enabled button once (navigation + days) to exercise listeners
        clickAll(new CalendarPanel(LocalDate.of(2024, 3, 5), max, picked::add));
        assertTrue(picked.size() > 3);
    }

    private static void clickAll(java.awt.Container c) {
        for (Component child : c.getComponents()) {
            if (child instanceof javax.swing.JButton b && b.isEnabled() && !b.getText().equals("»")) {
                b.doClick(0);
            } else if (child instanceof java.awt.Container inner) {
                clickAll(inner);
            }
        }
    }

    @Test
    void gradeRendererColours() {
        assertEquals(GradeCellRenderer.EXCELLENT, GradeCellRenderer.colorFor(95));
        assertEquals(GradeCellRenderer.GOOD, GradeCellRenderer.colorFor(80));
        assertEquals(GradeCellRenderer.PASS, GradeCellRenderer.colorFor(60));
        assertEquals(GradeCellRenderer.FAIL, GradeCellRenderer.colorFor(59.99));
        GradeCellRenderer r = new GradeCellRenderer();
        JTable table = new JTable(1, 1);
        Component c = r.getTableCellRendererComponent(table, 91.5, false, false, 0, 0);
        assertEquals(GradeCellRenderer.EXCELLENT, c.getBackground());
        assertEquals("91.50", r.getText());
        assertEquals("A- grade", r.getToolTipText());
        Component sel = r.getTableCellRendererComponent(table, 40.0, true, false, 0, 0);
        assertNotEquals(GradeCellRenderer.FAIL, sel.getBackground());
        r.getTableCellRendererComponent(table, "text", false, false, 0, 0);
        assertEquals("text", r.getText());
    }

    @Test
    void logPanelAndHandler() throws Exception {
        LogPanel panel = new LogPanel();
        panel.append("from test thread");
        SwingUtilities.invokeAndWait(() -> panel.append("from EDT"));
        SwingUtilities.invokeAndWait(() -> { });
        assertTrue(panel.getText().contains("from test thread"));
        assertTrue(panel.getText().matches("(?s)\\[\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}] .*"));
        SwingUtilities.invokeAndWait(() -> {
            for (int i = 0; i < LogPanel.MAX_LINES + 10; i++) {
                panel.append("line " + i);
            }
        });
        assertFalse(panel.getText().contains("from EDT"), "oldest lines dropped");
        SwingUtilities.invokeAndWait(panel::clear);
        assertEquals("", panel.getText());

        List<String> sink = new ArrayList<>();
        UiLogHandler handler = new UiLogHandler(sink::add, Level.INFO);
        handler.publish(new LogRecord(Level.FINE, "ignored"));
        LogRecord rec = new LogRecord(Level.WARNING, "Value {0}");
        rec.setParameters(new Object[]{42});
        rec.setLoggerName("com.sms.service.StudentManagerImpl");
        rec.setThrown(new IllegalStateException("boom"));
        handler.publish(rec);
        handler.publish(null);
        LogRecord anonymous = new LogRecord(Level.SEVERE, "no logger");
        handler.publish(anonymous);
        handler.flush();
        handler.close();
        assertEquals(2, sink.size());
        assertEquals("WARNING StudentManagerImpl: Value 42 (java.lang.IllegalStateException: boom)", sink.get(0));
        assertEquals("SEVERE : no logger", sink.get(1));
    }

    @Test
    void chartsContainExpectedData() {
        List<Student> students = SampleDataSeeder.generateStudents(30, 7);
        for (SmsCharts.Kind kind : SmsCharts.Kind.values()) {
            JFreeChart chart = SmsCharts.create(kind, students);
            assertEquals(kind.toString(), chart.getTitle().getText());
            assertNotNull(chart.getCategoryPlot().getDataset());
        }
        CategoryDataset hist = SmsCharts.create(SmsCharts.Kind.GRADE_DISTRIBUTION, students).getCategoryPlot().getDataset();
        int total = 0;
        for (int c = 0; c < hist.getColumnCount(); c++) {
            total += hist.getValue(0, c).intValue();
        }
        assertEquals(30, total);
        assertEquals(3, SmsCharts.toDataset("s", Map.of("a", 1, "b", 2, "c", 3)).getColumnCount());
        JFreeChart empty = SmsCharts.create(SmsCharts.Kind.AVERAGE_OVER_TIME, List.of());
        assertEquals(0, empty.getCategoryPlot().getDataset().getColumnCount());
    }
}
