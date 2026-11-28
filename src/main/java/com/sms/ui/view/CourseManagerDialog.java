package com.sms.ui.view;

import com.sms.domain.Course;
import com.sms.exception.ValidationException;
import com.sms.ui.component.InputFilters;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.table.AbstractTableModel;
import javax.swing.text.AbstractDocument;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Window;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Course catalogue editor: add, rename or re-weight (credits) and delete courses.
 * The list refreshes automatically through {@link #setCourses(List)} when the model changes.
 */
public final class CourseManagerDialog extends JDialog {

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;

    /** Rows of the course table. */
    private final CourseTableModel model = new CourseTableModel();
    /** Table listing all courses. */
    private final JTable table = new JTable(model);
    /** Course code input. */
    private final JTextField code = new JTextField(8);
    /** Course name input. */
    private final JTextField name = new JTextField(20);
    /** Credits input (1-30). */
    private final JSpinner credits = new JSpinner(new SpinnerNumberModel(5, 1, 30, 1));

    /**
     * Creates the dialog (non-modal, so the main window keeps updating).
     *
     * @param owner    parent window
     * @param courses  current courses
     * @param onSave   called with a course to insert/update
     * @param onDelete called with a course code to delete
     */
    public CourseManagerDialog(Window owner, List<Course> courses, Consumer<Course> onSave, Consumer<String> onDelete) {
        super(owner, "Manage courses", ModalityType.MODELESS);
        ((AbstractDocument) code.getDocument()).setDocumentFilter(InputFilters.courseCodeFilter());
        code.setToolTipText("Course code such as CS101 or MATH-201");
        credits.setToolTipText("Credits are used as weights for the GPA");
        setCourses(courses);

        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getSelectionModel().addListSelectionListener(e -> {
            int row = table.getSelectedRow();
            if (!e.getValueIsAdjusting() && row >= 0) {
                Course c = model.get(table.convertRowIndexToModel(row));
                code.setText(c.courseCode());
                name.setText(c.courseName());
                credits.setValue(c.credits());
            }
        });
        table.setAutoCreateRowSorter(true);

        JButton save = new JButton("Add / update");
        save.addActionListener(e -> {
            try {
                onSave.accept(new Course(code.getText(), name.getText(), (Integer) credits.getValue()));
                code.setText("");
                name.setText("");
                code.requestFocusInWindow();
            } catch (ValidationException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Invalid course", JOptionPane.WARNING_MESSAGE);
            }
        });
        JButton delete = new JButton("Delete selected");
        delete.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row >= 0) {
                onDelete.accept(model.get(table.convertRowIndexToModel(row)).courseCode());
            }
        });
        JButton close = new JButton("Close");
        close.addActionListener(e -> dispose());

        JPanel form = new JPanel(new FlowLayout(FlowLayout.LEFT));
        form.add(new JLabel("Code:"));
        form.add(code);
        form.add(new JLabel("Name:"));
        form.add(name);
        form.add(new JLabel("Credits:"));
        form.add(credits);
        form.add(save);

        JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        south.add(delete);
        south.add(close);

        JScrollPane scroll = new JScrollPane(table);
        scroll.setPreferredSize(new Dimension(620, 260));
        JPanel content = new JPanel(new BorderLayout(6, 6));
        content.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        content.add(form, BorderLayout.NORTH);
        content.add(scroll, BorderLayout.CENTER);
        content.add(south, BorderLayout.SOUTH);
        setContentPane(content);
        getRootPane().setDefaultButton(save);
        pack();
        setLocationRelativeTo(owner);
    }

    /**
     * Replaces the displayed courses.
     *
     * @param courses all courses
     */
    public void setCourses(List<Course> courses) {
        model.setCourses(courses);
    }

    /** Table model for courses. */
    private static final class CourseTableModel extends AbstractTableModel {
        /** Creates an empty model. */
        CourseTableModel() {
        }

        /** Serialization version identifier. */
        private static final long serialVersionUID = 1L;
        /** Courses shown in the table. */
        private transient List<Course> rows = new ArrayList<>();

        /**
         * Replaces all rows.
         *
         * @param courses new rows
         */
        void setCourses(List<Course> courses) {
            rows = new ArrayList<>(courses);
            fireTableDataChanged();
        }

        /**
         * Returns the course in a row.
         *
         * @param row model row
         * @return the course
         */
        Course get(int row) {
            return rows.get(row);
        }

        @Override
        public int getRowCount() {
            return rows.size();
        }

        @Override
        public int getColumnCount() {
            return 3;
        }

        @Override
        public String getColumnName(int c) {
            return new String[]{"Code", "Name", "Credits"}[c];
        }

        @Override
        public Class<?> getColumnClass(int c) {
            return c == 2 ? Integer.class : String.class;
        }

        @Override
        public Object getValueAt(int r, int c) {
            Course course = rows.get(r);
            return switch (c) {
                case 0 -> course.courseCode();
                case 1 -> course.courseName();
                default -> course.credits();
            };
        }
    }
}
