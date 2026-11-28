package com.sms.ui.view;

import com.sms.domain.Course;
import com.sms.domain.Student;
import com.sms.exception.ValidationException;
import com.sms.ui.controller.StudentFormData;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.util.List;
import java.util.Optional;

/**
 * Modal "Update Student" dialog, pre-populated with the data loaded from the database.
 * Validation errors are shown inside the dialog so the user can correct them without losing edits.
 */
public final class StudentEditDialog extends JDialog {

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;

    /** Form in edit mode (ID read-only). */
    private final StudentFormPanel form = new StudentFormPanel(true);
    /** Student as loaded from the database. */
    private final transient Student original;
    /** Edited student, {@code null} if cancelled. */
    private transient Student result;

    /**
     * Creates the dialog.
     *
     * @param owner   parent window
     * @param student current data (its version is kept for optimistic locking)
     * @param courses available courses
     */
    public StudentEditDialog(Window owner, Student student, List<Course> courses) {
        super(owner, "Update student " + student.getStudentID(), ModalityType.APPLICATION_MODAL);
        this.original = student;
        form.setCourses(courses);
        form.setStudent(student);

        JLabel info = new JLabel("<html>Editing version " + student.getVersion()
                + ". If someone else saves first you will be asked to reload.</html>");
        info.setBorder(BorderFactory.createEmptyBorder(8, 8, 0, 8));

        JButton save = new JButton("Save changes");
        JButton cancel = new JButton("Cancel");
        save.addActionListener(e -> save());
        cancel.addActionListener(e -> dispose());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(cancel);
        buttons.add(save);

        getContentPane().add(info, BorderLayout.NORTH);
        getContentPane().add(form, BorderLayout.CENTER);
        getContentPane().add(buttons, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(save);
        getRootPane().registerKeyboardAction(e -> dispose(), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        pack();
        setMinimumSize(getSize());
        setLocationRelativeTo(owner);
    }

    /** Validates the form and closes the dialog with the edited student. */
    private void save() {
        StudentFormData d = form.getFormData();
        try {
            Student edited = original.copy(); // keeps ID, version and course grades
            edited.setName(d.name());
            edited.setAge(d.age());
            edited.setGrade(d.grade());
            edited.setEnrollmentDate(d.enrollmentDate());
            edited.setCourses(d.courses());
            result = edited;
            dispose();
        } catch (ValidationException ex) {
            form.highlight(ex.getField());
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Invalid input", JOptionPane.WARNING_MESSAGE);
        }
    }

    /**
     * Shows the dialog and waits until it is closed.
     *
     * @return the edited student, or empty if cancelled
     */
    public Optional<Student> showDialog() {
        setVisible(true);
        return Optional.ofNullable(result);
    }
}
