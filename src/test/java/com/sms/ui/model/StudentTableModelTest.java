package com.sms.ui.model;

import com.sms.domain.Student;
import com.sms.domain.StudentSortField;
import org.junit.jupiter.api.Test;

import javax.swing.event.TableModelEvent;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StudentTableModelTest {

    @Test
    void exposesStudentsAsRows() {
        StudentTableModel model = new StudentTableModel();
        List<TableModelEvent> events = new ArrayList<>();
        model.addTableModelListener(events::add);
        Student s = new Student("T01", "Table Person", 22, 88.5, LocalDate.of(2023, 9, 1), List.of("CS101", "MATH201"));
        model.setStudents(List.of(s));
        assertEquals(1, events.size());
        assertEquals(1, model.getRowCount());
        assertEquals(8, model.getColumnCount());
        assertEquals("Grade", model.getColumnName(StudentTableModel.GRADE_COLUMN));
        assertEquals(Double.class, model.getColumnClass(3));
        assertFalse(model.isCellEditable(0, 0));
        Object[] expected = {"T01", "Table Person", 22, 88.5, "B+", 3.3, LocalDate.of(2023, 9, 1), "CS101, MATH201"};
        for (int c = 0; c < expected.length; c++) {
            assertEquals(expected[c], model.getValueAt(0, c));
        }
        assertThrows(IndexOutOfBoundsException.class, () -> model.getValueAt(0, 99));
        assertSame(s, model.getStudentAt(0));
        assertEquals(0, model.indexOf("T01"));
        assertEquals(-1, model.indexOf("X"));
        assertEquals(List.of(s), model.getStudents());
        assertEquals(StudentSortField.NAME, model.sortFieldForColumn(1).orElseThrow());
        assertTrue(model.sortFieldForColumn(7).isEmpty());
        assertTrue(model.sortFieldForColumn(-1).isEmpty());
        assertTrue(model.sortFieldForColumn(8).isEmpty());
    }
}
