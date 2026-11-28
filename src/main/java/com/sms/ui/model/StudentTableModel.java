package com.sms.ui.model;

import com.sms.domain.Student;
import com.sms.domain.StudentSortField;

import javax.swing.table.AbstractTableModel;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Swing table model for a list of students (the rows of the current page or search result).
 * Read-only: editing happens through the update dialog.
 */
public class StudentTableModel extends AbstractTableModel {
    /** Creates an empty model. */
    public StudentTableModel() {
    }

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;

    /** Column index of the grade (used to install the colour renderer). */
    public static final int GRADE_COLUMN = 3;

    /** Column headers. */
    private static final String[] COLUMNS = {"Student ID", "Name", "Age", "Grade", "Letter", "GPA", "Enrolled", "Courses"};
    /** Column classes (used for alignment and renderers). */
    private static final Class<?>[] TYPES = {String.class, String.class, Integer.class, Double.class, String.class,
            Double.class, LocalDate.class, String.class};
    /** Sort field per column ({@code null} = not sortable). */
    private static final StudentSortField[] SORT_FIELDS = {StudentSortField.ID, StudentSortField.NAME, StudentSortField.AGE,
            StudentSortField.GRADE, StudentSortField.GRADE, StudentSortField.GRADE, StudentSortField.ENROLLMENT_DATE, null};

    /** Current rows. */
    private transient List<Student> rows = new ArrayList<>();

    /**
     * Replaces all rows.
     *
     * @param students new rows
     */
    public void setStudents(List<Student> students) {
        this.rows = new ArrayList<>(students);
        fireTableDataChanged();
    }

    /**
     * Returns the student shown in a row.
     *
     * @param row model row index
     * @return the student
     * @throws IndexOutOfBoundsException for an invalid row
     */
    public Student getStudentAt(int row) {
        return rows.get(row);
    }

    /**
     * Finds the row of a student.
     *
     * @param studentId the ID
     * @return row index or -1
     */
    public int indexOf(String studentId) {
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).getStudentID().equals(studentId)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Returns a copy of all rows.
     *
     * @return rows
     */
    public List<Student> getStudents() {
        return List.copyOf(rows);
    }

    /**
     * Maps a column to the field used for server-side sorting.
     *
     * @param column column index
     * @return sort field, empty for unsortable columns (courses)
     */
    public Optional<StudentSortField> sortFieldForColumn(int column) {
        if (column < 0 || column >= SORT_FIELDS.length) {
            return Optional.empty();
        }
        return Optional.ofNullable(SORT_FIELDS[column]);
    }

    @Override
    public int getRowCount() {
        return rows.size();
    }

    @Override
    public int getColumnCount() {
        return COLUMNS.length;
    }

    @Override
    public String getColumnName(int column) {
        return COLUMNS[column];
    }

    @Override
    public Class<?> getColumnClass(int column) {
        return TYPES[column];
    }

    @Override
    public boolean isCellEditable(int row, int column) {
        return false;
    }

    @Override
    public Object getValueAt(int row, int column) {
        Student s = rows.get(row);
        return switch (column) {
            case 0 -> s.getStudentID();
            case 1 -> s.getName();
            case 2 -> s.getAge();
            case 3 -> s.getGrade();
            case 4 -> s.getLetterGrade();
            case 5 -> s.calculateGPA();
            case 6 -> s.getEnrollmentDate();
            case 7 -> String.join(", ", s.getCourses());
            default -> throw new IndexOutOfBoundsException("column " + column);
        };
    }
}
