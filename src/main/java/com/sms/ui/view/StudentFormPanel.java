package com.sms.ui.view;

import com.sms.domain.Course;
import com.sms.domain.Student;
import com.sms.domain.StudentIdGenerator;
import com.sms.domain.StudentValidator;
import com.sms.ui.component.DatePicker;
import com.sms.ui.component.FieldValidator;
import com.sms.ui.component.InputFilters;
import com.sms.ui.controller.StudentFormData;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JFormattedTextField;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.text.AbstractDocument;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The input panel: one widget per student attribute, each with real-time validation
 * (document filters block invalid characters, red borders + tooltips explain the rules).
 * Used in the main window (for adding) and in the edit dialog (ID read-only).
 */
public final class StudentFormPanel extends JPanel {

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;

    /** Student ID input. */
    private final JTextField idField = new JTextField(14);
    /** Generate the ID automatically on "Add". */
    private final JCheckBox autoId = new JCheckBox("Auto", true);
    /** Generates an ID immediately. */
    private final JButton generateId = new JButton("New");
    /** Name input. */
    private final JTextField nameField = new JTextField(18);
    /** Age spinner limited to 18-100. */
    private final JSpinner ageSpinner = new JSpinner(new SpinnerNumberModel(20, StudentValidator.MIN_AGE, StudentValidator.MAX_AGE, 1));
    /** Grade slider (whole points). */
    private final JSlider gradeSlider = new JSlider(0, 100, 75);
    /** Grade with two decimals. */
    private final JFormattedTextField gradeField = new JFormattedTextField();
    /** Enrollment date picker (not after today). */
    private final DatePicker datePicker = new DatePicker(LocalDate.now(), LocalDate.now());
    /** Courses offered in the list. */
    private final DefaultListModel<Course> courseModel = new DefaultListModel<>();
    /** Multi-select list of courses. */
    private final JList<Course> courseList = new JList<>(courseModel);
    /** Opens the course catalogue. */
    private final JButton manageCourses = new JButton("Manage courses…");

    /** Live validator of the ID field. */
    private final transient FieldValidator idValidator;
    /** Live validator of the name field. */
    private final transient FieldValidator nameValidator;
    /** Live validator of the grade field. */
    private final transient FieldValidator gradeValidator;
    /** Prevents feedback loops while slider and text field update each other. */
    private boolean syncing;

    /**
     * Builds the form.
     *
     * @param editMode {@code true} for the edit dialog (ID is fixed)
     */
    public StudentFormPanel(boolean editMode) {
        super(new BorderLayout());
        ((AbstractDocument) idField.getDocument()).setDocumentFilter(InputFilters.studentIdFilter());
        ((AbstractDocument) nameField.getDocument()).setDocumentFilter(InputFilters.nameFilter());

        idValidator = FieldValidator.attach(idField, t -> autoId.isSelected() || StudentValidator.isValidStudentId(t),
                "Unique ID: 3-36 letters/digits. Tick 'Auto' to generate one.",
                "Student ID must be 3-36 letters or digits");
        nameValidator = FieldValidator.attach(nameField, StudentValidator::isValidName,
                "Full name: letters, single spaces and hyphens (e.g. Anne-Marie Smith)",
                "Name may only contain letters, single spaces and hyphens (min. 2 characters)");
        gradeValidator = FieldValidator.attach(gradeField, StudentFormPanel::isValidGradeText,
                "Overall grade 0.00 - 100.00 (max. two decimals); drag the slider or type",
                "Grade must be a number between 0 and 100 with at most two decimals");

        ageSpinner.setToolTipText("Age between " + StudentValidator.MIN_AGE + " and " + StudentValidator.MAX_AGE);
        ((JSpinner.DefaultEditor) ageSpinner.getEditor()).getTextField().setColumns(4);

        gradeSlider.setMajorTickSpacing(25);
        gradeSlider.setMinorTickSpacing(5);
        gradeSlider.setPaintTicks(true);
        gradeSlider.setPaintLabels(true);
        gradeSlider.setToolTipText("Drag to set the grade (whole points); type in the box for decimals");
        gradeField.setColumns(6);
        gradeField.setHorizontalAlignment(JTextField.RIGHT);
        gradeField.setText("75.00");
        gradeSlider.addChangeListener(e -> {
            if (!syncing) {
                syncing = true;
                gradeField.setText(String.format(Locale.ROOT, "%.2f", (double) gradeSlider.getValue()));
                syncing = false;
            }
        });
        gradeField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            private void sync() {
                if (!syncing && isValidGradeText(gradeField.getText())) {
                    syncing = true;
                    gradeSlider.setValue((int) Math.round(parseGrade(gradeField.getText())));
                    syncing = false;
                }
            }

            @Override
            public void insertUpdate(javax.swing.event.DocumentEvent e) {
                sync();
            }

            @Override
            public void removeUpdate(javax.swing.event.DocumentEvent e) {
                sync();
            }

            @Override
            public void changedUpdate(javax.swing.event.DocumentEvent e) {
                sync();
            }
        });

        autoId.setToolTipText("Generate a unique ID automatically when the student is added");
        autoId.addActionListener(e -> updateIdState());
        generateId.setToolTipText("Generate a new ID now (you may still edit it)");
        generateId.addActionListener(e -> {
            autoId.setSelected(false);
            idField.setText(StudentIdGenerator.generate());
            updateIdState();
        });

        courseList.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        courseList.setVisibleRowCount(6);
        courseList.setToolTipText("Ctrl/Shift + click to enrol in several courses");
        courseList.setCellRenderer(new DefaultListCellRenderer() {
            private static final long serialVersionUID = 1L;

            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean sel, boolean focus) {
                Object text = value instanceof Course c ? c.displayLabel() : value;
                return super.getListCellRendererComponent(list, text, index, sel, focus);
            }
        });

        JPanel grid = new JPanel(new GridBagLayout());
        int row = 0;
        JPanel idRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        idRow.add(idField);
        if (!editMode) {
            idRow.add(autoId);
            idRow.add(generateId);
        }
        addRow(grid, row++, "Student ID", idRow);
        addRow(grid, row++, "Name", nameField);
        JPanel ageRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        ageRow.add(ageSpinner);
        addRow(grid, row++, "Age", ageRow);
        JPanel gradeRow = new JPanel(new BorderLayout(6, 0));
        gradeRow.add(gradeSlider, BorderLayout.CENTER);
        gradeRow.add(gradeField, BorderLayout.EAST);
        addRow(grid, row++, "Grade", gradeRow);
        JPanel dateRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        dateRow.add(datePicker);
        addRow(grid, row++, "Enrollment date", dateRow);
        JPanel coursesPanel = new JPanel(new BorderLayout(0, 4));
        coursesPanel.add(new JScrollPane(courseList), BorderLayout.CENTER);
        JPanel courseButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        JButton clearSel = new JButton("Clear selection");
        clearSel.addActionListener(e -> courseList.clearSelection());
        courseButtons.add(clearSel);
        if (!editMode) {
            courseButtons.add(manageCourses);
        }
        coursesPanel.add(courseButtons, BorderLayout.SOUTH);
        addRow(grid, row, "Courses", coursesPanel);

        add(grid, BorderLayout.NORTH);
        setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));

        if (editMode) {
            idField.setEditable(false);
            autoId.setSelected(false);
        }
        updateIdState();
    }

    /**
     * Adds a labelled row to the form grid.
     *
     * @param grid  grid panel
     * @param row   row index
     * @param label label text
     * @param field input component
     */
    private static void addRow(JPanel grid, int row, String label, JComponent field) {
        GridBagConstraints l = new GridBagConstraints();
        l.gridx = 0;
        l.gridy = row;
        l.anchor = GridBagConstraints.NORTHWEST;
        l.insets = new Insets(6, 0, 4, 8);
        JLabel lbl = new JLabel(label + ":");
        lbl.setLabelFor(field);
        grid.add(lbl, l);
        GridBagConstraints f = new GridBagConstraints();
        f.gridx = 1;
        f.gridy = row;
        f.weightx = 1;
        f.fill = GridBagConstraints.HORIZONTAL;
        f.insets = new Insets(2, 0, 2, 0);
        grid.add(field, f);
    }

    /** Enables/disables the ID field according to the "Auto" checkbox. */
    private void updateIdState() {
        boolean auto = autoId.isSelected();
        if (idField.isEditable() || auto) {
            idField.setEnabled(!auto);
            if (auto) {
                idField.setText("");
            }
        }
        idValidator.update();
    }

    /**
     * Live validation rule of the grade field.
     *
     * @param text the text
     * @return {@code true} if it is a valid grade
     */
    private static boolean isValidGradeText(String text) {
        try {
            return StudentValidator.isValidGrade(parseGrade(text));
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /**
     * Parses grade text ({@code ,} accepted as decimal separator).
     *
     * @param text the text
     * @return the value
     * @throws NumberFormatException if not a number
     */
    private static double parseGrade(String text) {
        return Double.parseDouble(text.trim().replace(',', '.'));
    }

    // ------------------------------------------------------------------ API used by the view

    /**
     * Registers the action of the "Manage courses…" button.
     *
     * @param action the action
     */
    public void onManageCourses(Runnable action) {
        manageCourses.addActionListener(e -> action.run());
    }

    /**
     * Reads the form. The grade text is parsed leniently; invalid text yields {@code -1} so the
     * service reports a proper validation message.
     *
     * @return the entered values
     */
    public StudentFormData getFormData() {
        double grade;
        try {
            grade = parseGrade(gradeField.getText());
        } catch (NumberFormatException e) {
            grade = -1;
        }
        List<String> codes = courseList.getSelectedValuesList().stream().map(Course::courseCode).toList();
        return new StudentFormData(autoId.isSelected() ? "" : idField.getText(), nameField.getText(),
                (Integer) ageSpinner.getValue(), grade, datePicker.getDate().orElse(null), codes);
    }

    /**
     * Fills the form from a student.
     *
     * @param s the student
     */
    public void setStudent(Student s) {
        autoId.setSelected(false);
        idField.setText(s.getStudentID());
        updateIdState();
        nameField.setText(s.getName());
        ageSpinner.setValue(s.getAge());
        gradeField.setText(String.format(Locale.ROOT, "%.2f", s.getGrade()));
        datePicker.setDate(s.getEnrollmentDate());
        selectCourses(s.getCourses());
    }

    /**
     * Selects courses by code, adding unknown codes to the list.
     *
     * @param codes course codes
     */
    private void selectCourses(List<String> codes) {
        List<Integer> indices = new ArrayList<>();
        for (String code : codes) {
            int idx = indexOfCourse(code);
            if (idx < 0) {
                courseModel.addElement(new Course(code, code, 5));
                idx = courseModel.size() - 1;
            }
            indices.add(idx);
        }
        courseList.setSelectedIndices(indices.stream().mapToInt(Integer::intValue).toArray());
    }

    /**
     * Finds a course in the list model.
     *
     * @param code course code
     * @return index or -1
     */
    private int indexOfCourse(String code) {
        for (int i = 0; i < courseModel.size(); i++) {
            if (courseModel.get(i).courseCode().equals(code)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Replaces the course list, keeping the current selection where possible.
     *
     * @param courses all courses
     */
    public void setCourses(List<Course> courses) {
        List<String> selected = courseList.getSelectedValuesList().stream().map(Course::courseCode).toList();
        courseModel.clear();
        courses.forEach(courseModel::addElement);
        selectCourses(selected);
    }

    /**
     * Resets every field to its default.
     */
    public void clear() {
        autoId.setSelected(true);
        updateIdState();
        nameField.setText("");
        ageSpinner.setValue(20);
        gradeField.setText("75.00");
        datePicker.setDate(LocalDate.now());
        courseList.clearSelection();
        nameValidator.reset();
        gradeValidator.reset();
        idValidator.reset();
        nameField.requestFocusInWindow();
    }

    /**
     * Marks a field invalid and focuses it.
     *
     * @param field field name from {@link com.sms.exception.ValidationException#getField()}
     */
    public void highlight(String field) {
        switch (field) {
            case "studentID" -> {
                idValidator.markInvalid();
                idField.requestFocusInWindow();
            }
            case "name" -> {
                nameValidator.markInvalid();
                nameField.requestFocusInWindow();
            }
            case "grade" -> {
                gradeValidator.markInvalid();
                gradeField.requestFocusInWindow();
            }
            case "enrollmentDate" -> {
                datePicker.markInvalid();
                datePicker.getTextField().requestFocusInWindow();
            }
            case "age" -> ageSpinner.requestFocusInWindow();
            case "courses" -> courseList.requestFocusInWindow();
            default -> {
                // unknown field: nothing to highlight
            }
        }
    }

    /**
     * Tells whether all text inputs currently pass their live validation.
     *
     * @return {@code true} if the form looks valid
     */
    public boolean isFormValid() {
        return idValidator.isValid() && nameValidator.isValid() && gradeValidator.isValid() && datePicker.isInputValid()
                && datePicker.getDate().isPresent();
    }

    /**
     * Returns the name field (initial focus).
     *
     * @return the name field (initial focus)
     */
    public JTextField getNameField() {
        return nameField;
    }
}
