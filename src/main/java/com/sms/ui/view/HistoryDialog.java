package com.sms.ui.view;

import com.sms.repository.HistoryEntry;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Window;
import java.util.List;
import java.util.Locale;

/**
 * Shows the archived versions of a student (written by the database triggers).
 */
public final class HistoryDialog extends JDialog {

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;

    /**
     * Creates the dialog.
     *
     * @param owner     parent window
     * @param studentId the student
     * @param history   archived versions, newest first
     */
    public HistoryDialog(Window owner, String studentId, List<HistoryEntry> history) {
        super(owner, "Change history of " + studentId, ModalityType.APPLICATION_MODAL);
        DefaultTableModel model = new DefaultTableModel(
                new Object[]{"Changed at (UTC)", "Change", "Version", "Name", "Age", "Grade", "Enrolled"}, 0) {
            private static final long serialVersionUID = 1L;

            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        for (HistoryEntry h : history) {
            model.addRow(new Object[]{h.changedAt(), h.changeType(), h.version(), h.name(), h.age(),
                    String.format(Locale.ROOT, "%.2f", h.grade()), h.enrollmentDate()});
        }
        JTable table = new JTable(model);
        table.setFillsViewportHeight(true);
        table.getColumnModel().getColumn(0).setPreferredWidth(150);
        JScrollPane scroll = new JScrollPane(table);
        scroll.setPreferredSize(new Dimension(720, 260));

        JLabel header = new JLabel(history.isEmpty()
                ? "No earlier versions - this student has never been changed."
                : history.size() + " earlier version(s). Each update or deletion archives the previous state.");
        header.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        JButton close = new JButton("Close");
        close.addActionListener(e -> dispose());
        JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        south.add(close);
        getContentPane().add(header, BorderLayout.NORTH);
        getContentPane().add(scroll, BorderLayout.CENTER);
        getContentPane().add(south, BorderLayout.SOUTH);
        pack();
        setLocationRelativeTo(owner);
    }
}
