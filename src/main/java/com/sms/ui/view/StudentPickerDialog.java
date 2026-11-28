package com.sms.ui.view;

import com.sms.domain.Student;

import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Window;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * Modal dialog to find a student by name, ID or course (live search while typing, run on a
 * {@link SwingWorker}). Used by "Remove", "Update" and "History" when no table row is selected.
 */
public final class StudentPickerDialog extends JDialog {

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;

    /** Search input. */
    private final JTextField query = new JTextField(24);
    /** Matches shown in the list. */
    private final DefaultListModel<Student> model = new DefaultListModel<>();
    /** Matching students. */
    private final JList<Student> list = new JList<>(model);
    /** Shows the match count or a hint. */
    private final JLabel hint = new JLabel(" ");
    /** Search function supplied by the controller. */
    private final transient Function<String, List<Student>> search;
    /** Delays searching until typing pauses. */
    private final Timer debounce;
    /** Chosen student ID, {@code null} if cancelled. */
    private String chosen;

    /**
     * Creates the dialog.
     *
     * @param owner  parent window
     * @param title  title
     * @param search search function
     */
    public StudentPickerDialog(Window owner, String title, Function<String, List<Student>> search) {
        super(owner, title, ModalityType.APPLICATION_MODAL);
        this.search = search;
        debounce = new Timer(250, e -> runSearch());
        debounce.setRepeats(false);

        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer(new DefaultListCellRenderer() {
            private static final long serialVersionUID = 1L;

            @Override
            public Component getListCellRendererComponent(JList<?> l, Object value, int index, boolean selected, boolean focus) {
                Object text = value instanceof Student s
                        ? s.getStudentID() + "  -  " + s.getName() + "  (" + String.join(", ", s.getCourses()) + ")"
                        : value;
                return super.getListCellRendererComponent(l, text, index, selected, focus);
            }
        });
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    accept();
                }
            }
        });
        query.addKeyListener(new KeyAdapter() {
            @Override
            public void keyReleased(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_DOWN && !model.isEmpty()) {
                    list.requestFocusInWindow();
                    list.setSelectedIndex(0);
                } else if (e.getKeyCode() != KeyEvent.VK_ENTER) {
                    debounce.restart();
                }
            }
        });
        query.addActionListener(e -> {
            if (model.size() == 1) {
                list.setSelectedIndex(0);
            }
            accept();
        });

        JPanel top = new JPanel(new BorderLayout(6, 6));
        top.add(new JLabel("Search name, ID or course:"), BorderLayout.NORTH);
        top.add(query, BorderLayout.CENTER);
        JButton ok = new JButton("Select");
        JButton cancel = new JButton("Cancel");
        ok.addActionListener(e -> accept());
        cancel.addActionListener(e -> dispose());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(hint);
        buttons.add(cancel);
        buttons.add(ok);

        JPanel content = new JPanel(new BorderLayout(6, 6));
        content.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 10, 10, 10));
        content.add(top, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(list);
        scroll.setPreferredSize(new Dimension(480, 260));
        content.add(scroll, BorderLayout.CENTER);
        content.add(buttons, BorderLayout.SOUTH);
        setContentPane(content);
        getRootPane().registerKeyboardAction(e -> dispose(), KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        pack();
        setLocationRelativeTo(owner);
        runSearch();
    }

    /** Searches in the background and shows the matches. */
    private void runSearch() {
        String q = query.getText();
        hint.setText("Searching…");
        new SwingWorker<List<Student>, Void>() {
            @Override
            protected List<Student> doInBackground() {
                return search.apply(q);
            }

            @Override
            protected void done() {
                if (!q.equals(query.getText())) {
                    return; // outdated
                }
                try {
                    List<Student> found = get();
                    model.clear();
                    found.forEach(model::addElement);
                    hint.setText(found.size() + " match(es)");
                } catch (Exception ex) {
                    hint.setText("Search failed: " + ex.getMessage());
                }
            }
        }.execute();
    }

    /** Closes the dialog with the selected student. */
    private void accept() {
        Student s = list.getSelectedValue();
        if (s == null) {
            hint.setText("Select a student first");
            return;
        }
        chosen = s.getStudentID();
        dispose();
    }

    /**
     * Shows the dialog and waits.
     *
     * @return the chosen ID or empty
     */
    public Optional<String> showDialog() {
        setVisible(true);
        debounce.stop();
        return Optional.ofNullable(chosen);
    }
}
