package com.sms.ui.view;

import com.sms.domain.Course;
import com.sms.domain.Student;
import com.sms.domain.StudentSortField;
import com.sms.repository.HistoryEntry;
import com.sms.service.ConflictStrategy;
import com.sms.service.GradeStatistics;
import com.sms.service.Page;
import com.sms.ui.component.GradeCellRenderer;
import com.sms.ui.component.LogPanel;
import com.sms.ui.controller.AverageFilter;
import com.sms.ui.controller.StudentController;
import com.sms.ui.controller.StudentFormData;
import com.sms.ui.controller.StudentView;
import com.sms.ui.model.StudentTableModel;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JToolBar;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableColumn;
import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Main window and Swing implementation of {@link StudentView}.
 *
 * <pre>
 * ┌ menu bar / tool bar ────────────────────────────────────────────────┐
 * │ Input panel (form + action buttons) │ Tabs: Students | Statistics &amp; │
 * │                                     │       Charts | Activity Log    │
 * ├ status bar (message · progress) ─────────────────────────────────────┤
 * </pre>
 *
 * Listeners used: action listeners (buttons/menus), a key listener with debounce for live search,
 * mouse listeners for double-click editing, context menu and column-header sorting, list selection
 * listener for the details pane, and a window listener for orderly shutdown.
 */
public final class MainFrame extends JFrame implements StudentView {

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;
    /** Date format used in the table. */
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy");
    /** Background refresh period. */
    public static final int REFRESH_INTERVAL_MS = 30_000;

    /** Controller receiving the user actions (set by {@link #bind}). */
    private transient StudentController controller;

    /** Input form for new students. */
    private final StudentFormPanel form = new StudentFormPanel(false);
    /** Rows of the student table. */
    private final StudentTableModel tableModel = new StudentTableModel();
    /** Student table. */
    private final JTable table = new JTable(tableModel);
    /** Details of the selected student. */
    private final JTextArea details = new JTextArea(7, 40);
    /** Live search input. */
    private final JTextField searchField = new JTextField(24);
    /** Shows "Page x of y". */
    private final JLabel pageLabel = new JLabel("Page 1 of 1");
    /** Go to the first page. */
    private final JButton firstPage = new JButton("«");
    /** Go to the previous page. */
    private final JButton prevPage = new JButton("‹ Prev");
    /** Go to the next page. */
    private final JButton nextPage = new JButton("Next ›");
    /** Go to the last page. */
    private final JButton lastPage = new JButton("»");
    /** Rows-per-page selector. */
    private final JComboBox<Integer> pageSize = new JComboBox<>(StudentController.PAGE_SIZES.toArray(new Integer[0]));
    /** Status message. */
    private final JLabel statusLabel = new JLabel("Ready");
    /** Number of students / matches. */
    private final JLabel countLabel = new JLabel(" ");
    /** Indeterminate progress bar shown while background work runs. */
    private final JProgressBar progress = new JProgressBar();
    /** Output tabs. */
    private final JTabbedPane tabs = new JTabbedPane();
    /** Statistics and charts tab. */
    private final StatisticsPanel statistics = new StatisticsPanel();
    /** Activity log tab. */
    private final LogPanel logPanel = new LogPanel();
    /** Delays the live search until the user pauses typing. */
    private final Timer searchDebounce;
    /** Periodic background refresh of the table. */
    private final Timer refreshTimer;
    /** Open course manager dialog, if any. */
    private transient CourseManagerDialog courseDialog;
    /** Latest course list (for the course dialog). */
    private transient List<Course> courses = List.of();
    /** Number of running background operations (progress bar visible while &gt; 0). */
    private int busyCount;

    /**
     * Builds the window (not yet visible, not yet bound to a controller).
     */
    public MainFrame() {
        super("Student Management System");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        searchDebounce = new Timer(300, e -> {
            if (controller != null) {
                controller.search(searchField.getText());
            }
        });
        searchDebounce.setRepeats(false);
        refreshTimer = new Timer(REFRESH_INTERVAL_MS, e -> {
            if (controller != null) {
                controller.backgroundRefresh();
            }
        });

        setJMenuBar(buildMenuBar());
        JPanel root = new JPanel(new BorderLayout());
        root.add(buildToolBar(), BorderLayout.NORTH);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, buildInputPanel(), buildOutputPanel());
        split.setResizeWeight(0.0);
        split.setContinuousLayout(true);
        split.setDividerLocation(480);
        root.add(split, BorderLayout.CENTER);
        root.add(buildStatusBar(), BorderLayout.SOUTH);
        setContentPane(root);
        installShortcuts();

        setMinimumSize(new Dimension(1100, 680));
        setPreferredSize(new Dimension(1320, 820));
        pack();
        setLocationRelativeTo(null);
    }

    /**
     * Connects the window to its controller and starts the background refresh timer.
     *
     * @param c the controller
     */
    public void bind(StudentController c) {
        this.controller = c;
        statistics.onCalculate(c::calculateAverage);
        form.onManageCourses(this::openCourseManager);
        pageSize.setSelectedItem(c.getPageSize());
        pageSize.addActionListener(e -> c.setPageSize((Integer) pageSize.getSelectedItem()));
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                refreshTimer.stop();
                searchDebounce.stop();
                c.stop();
            }
        });
        refreshTimer.start();
    }

    /**
     * Returns the activity log panel (the application routes java.util.logging into it).
     *
     * @return the log panel
     */
    public LogPanel getLogPanel() {
        return logPanel;
    }

    // ================================================================== construction

    /**
     * Creates a Swing action that forwards to the controller.
     *
     * @param name    action text
     * @param tooltip tooltip
     * @param body    controller call
     * @return the action
     */
    private Action action(String name, String tooltip, Consumer<StudentController> body) {
        Action a = new AbstractAction(name) {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                if (controller != null) {
                    body.accept(controller);
                }
            }
        };
        a.putValue(Action.SHORT_DESCRIPTION, tooltip);
        return a;
    }

    /** "Add Student" action. */
    private final transient Action addAction = action("Add Student", "Add the student entered in the form (Ctrl+N)", StudentController::addStudent);
    /** "Update Student" action. */
    private final transient Action updateAction = action("Update Student", "Edit the selected student (Ctrl+U or double-click)", StudentController::updateStudent);
    /** "Remove Student" action. */
    private final transient Action removeAction = action("Remove Student", "Remove the selected student, or search for one (Delete)", StudentController::removeStudent);
    /** "Display All Students" action. */
    private final transient Action displayAllAction = action("Display All Students", "Show all students, page by page (F5)", StudentController::displayAll);
    /** "Show History" action. */
    private final transient Action historyAction = action("Show History", "Show earlier versions of the selected student", StudentController::showHistory);
    /** "Export to CSV" action. */
    private final transient Action exportAction = action("Export to CSV", "Save all students as a CSV file (Ctrl+E)", StudentController::exportCsv);
    /** "Import from CSV" action. */
    private final transient Action importAction = action("Import from CSV", "Load students from a CSV file (Ctrl+I)", StudentController::importCsv);
    /** "Back up Database" action. */
    private final transient Action backupAction = action("Back up Database", "Save a copy of the database", StudentController::backupDatabase);

    /**
     * Builds the menu bar.
     *
     * @return the menu bar
     */
    private JMenuBar buildMenuBar() {
        JMenuBar bar = new JMenuBar();
        JMenu file = new JMenu("File");
        file.setMnemonic('F');
        file.add(new JMenuItem(importAction));
        file.add(new JMenuItem(exportAction));
        file.addSeparator();
        file.add(new JMenuItem(backupAction));
        file.addSeparator();
        JMenuItem exit = new JMenuItem("Exit");
        exit.addActionListener(e -> dispose());
        file.add(exit);

        JMenu students = new JMenu("Students");
        students.setMnemonic('S');
        students.add(new JMenuItem(addAction));
        students.add(new JMenuItem(updateAction));
        students.add(new JMenuItem(removeAction));
        students.addSeparator();
        students.add(new JMenuItem(displayAllAction));
        students.add(new JMenuItem(historyAction));
        JMenuItem clear = new JMenuItem("Clear Form");
        clear.addActionListener(e -> clearForm());
        students.add(clear);

        JMenu courseMenu = new JMenu("Courses");
        courseMenu.setMnemonic('C');
        JMenuItem manage = new JMenuItem("Manage Courses…");
        manage.addActionListener(e -> openCourseManager());
        courseMenu.add(manage);

        JMenu stats = new JMenu("Statistics");
        JMenuItem avg = new JMenuItem("Calculate Average");
        avg.addActionListener(e -> {
            tabs.setSelectedIndex(1);
            statistics.clickCalculate();
        });
        stats.add(avg);

        JMenu help = new JMenu("Help");
        JMenuItem shortcuts = new JMenuItem("Keyboard Shortcuts");
        shortcuts.addActionListener(e -> showInfo("Keyboard shortcuts", """
                Ctrl+N   Add student from form
                Ctrl+U   Update selected student (or double-click a row)
                Delete   Remove selected student
                Ctrl+F   Search
                Esc      Clear search
                F5       Display all students / refresh
                Ctrl+E   Export to CSV
                Ctrl+I   Import from CSV
                Click a column header to sort (click again to reverse)."""));
        JMenuItem about = new JMenuItem("About");
        about.addActionListener(e -> showInfo("About", """
                Advanced Student Management System 1.0
                Java Swing · SQLite (JDBC) · JFreeChart
                Layered MVC architecture with Singleton, Factory, Observer and Decorator patterns."""));
        help.add(shortcuts);
        help.add(about);

        bar.add(file);
        bar.add(students);
        bar.add(courseMenu);
        bar.add(stats);
        bar.add(help);
        return bar;
    }

    /**
     * Builds the tool bar with file actions and the live search field.
     *
     * @return the tool bar
     */
    private JToolBar buildToolBar() {
        JToolBar tb = new JToolBar();
        tb.setFloatable(false);
        tb.add(importAction);
        tb.add(exportAction);
        tb.add(backupAction);
        tb.addSeparator();
        JButton courseButton = new JButton("Manage Courses");
        courseButton.addActionListener(e -> openCourseManager());
        tb.add(courseButton);
        tb.add(historyAction);
        tb.addSeparator();
        tb.add(new JLabel(" Search: "));
        searchField.setMaximumSize(new Dimension(320, 28));
        searchField.setToolTipText("Live search by name, student ID, course code or course name (typo tolerant)");
        searchField.addKeyListener(new KeyAdapter() {
            @Override
            public void keyReleased(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ESCAPE) {
                    searchField.setText("");
                }
                searchDebounce.restart();
            }
        });
        tb.add(searchField);
        JButton clearSearch = new JButton("✕");
        clearSearch.setToolTipText("Clear search (Esc)");
        clearSearch.addActionListener(e -> {
            searchField.setText("");
            searchDebounce.restart();
        });
        tb.add(clearSearch);
        return tb;
    }

    /**
     * Builds the input panel: the student form plus the action buttons.
     *
     * @return the panel
     */
    private JComponent buildInputPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createTitledBorder("Student details"));
        panel.add(new JScrollPane(form, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER),
                BorderLayout.CENTER);

        JPanel buttons = new JPanel(new GridLayout(0, 2, 6, 6));
        buttons.setBorder(BorderFactory.createEmptyBorder(8, 6, 6, 6));
        buttons.add(new JButton(addAction));
        buttons.add(new JButton(updateAction));
        buttons.add(new JButton(removeAction));
        buttons.add(new JButton(displayAllAction));
        JButton average = new JButton("Calculate Average");
        average.setToolTipText("Open the statistics tab and compute the average grade");
        average.addActionListener(e -> {
            tabs.setSelectedIndex(1);
            statistics.clickCalculate();
        });
        buttons.add(average);
        JButton clear = new JButton("Clear Form");
        clear.addActionListener(e -> clearForm());
        buttons.add(clear);
        JButton export = new JButton(exportAction);
        JButton imp = new JButton(importAction);
        buttons.add(export);
        buttons.add(imp);
        panel.add(buttons, BorderLayout.SOUTH);
        panel.setPreferredSize(new Dimension(480, 600));
        panel.setMinimumSize(new Dimension(440, 400));
        return panel;
    }

    /**
     * Builds the tabbed output panel (students table, statistics/charts, log).
     *
     * @return the tabbed pane
     */
    private JComponent buildOutputPanel() {
        // --- students tab: table + pagination + details
        table.setAutoCreateRowSorter(false); // sorting is done in the database (all pages)
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setRowHeight(24);
        table.setFillsViewportHeight(true);
        table.getTableHeader().setReorderingAllowed(false);
        table.getTableHeader().setToolTipText("Click to sort, click again to reverse");
        table.setDefaultRenderer(LocalDate.class, new DefaultTableCellRenderer() {
            private static final long serialVersionUID = 1L;

            @Override
            protected void setValue(Object value) {
                setText(value instanceof LocalDate d ? d.format(DATE) : String.valueOf(value));
            }
        });
        table.getColumnModel().getColumn(5).setCellRenderer(new DefaultTableCellRenderer() {
            private static final long serialVersionUID = 1L;

            {
                setHorizontalAlignment(RIGHT);
            }

            @Override
            protected void setValue(Object value) {
                setText(value instanceof Number n ? String.format(java.util.Locale.ROOT, "%.2f", n.doubleValue()) : "");
            }
        });
        TableColumn gradeColumn = table.getColumnModel().getColumn(StudentTableModel.GRADE_COLUMN);
        gradeColumn.setCellRenderer(new GradeCellRenderer());
        int[] widths = {110, 180, 50, 70, 50, 50, 100, 220};
        for (int i = 0; i < widths.length; i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
        table.getTableHeader().addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int column = table.columnAtPoint(e.getPoint());
                tableModel.sortFieldForColumn(column).ifPresent(f -> {
                    if (controller != null) {
                        controller.sortBy(f);
                    }
                });
            }
        });
        JPopupMenu popup = new JPopupMenu();
        popup.add(new JMenuItem(updateAction));
        popup.add(new JMenuItem(removeAction));
        popup.add(new JMenuItem(historyAction));
        JMenuItem copyId = new JMenuItem("Copy Student ID");
        copyId.addActionListener(e -> getSelectedStudentId().ifPresent(id ->
                Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(id), null)));
        popup.add(copyId);
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e) && controller != null) {
                    getSelectedStudentId().ifPresent(controller::updateStudent);
                }
            }

            @Override
            public void mousePressed(MouseEvent e) {
                maybePopup(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                maybePopup(e);
            }

            private void maybePopup(MouseEvent e) {
                if (e.isPopupTrigger()) {
                    int row = table.rowAtPoint(e.getPoint());
                    if (row >= 0) {
                        table.setRowSelectionInterval(row, row);
                    }
                    popup.show(table, e.getX(), e.getY());
                }
            }
        });
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                showSelectedDetails();
            }
        });

        details.setEditable(false);
        details.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        details.setText("Select a student to see the details.");

        JPanel pager = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 2));
        firstPage.addActionListener(e -> controller.firstPage());
        prevPage.addActionListener(e -> controller.previousPage());
        nextPage.addActionListener(e -> controller.nextPage());
        lastPage.addActionListener(e -> controller.lastPage());
        firstPage.setToolTipText("First page");
        lastPage.setToolTipText("Last page");
        pager.add(firstPage);
        pager.add(prevPage);
        pager.add(pageLabel);
        pager.add(nextPage);
        pager.add(lastPage);
        pager.add(new JLabel("   Rows per page:"));
        pager.add(pageSize);

        JPanel tablePanel = new JPanel(new BorderLayout());
        tablePanel.add(new JScrollPane(table), BorderLayout.CENTER);
        tablePanel.add(pager, BorderLayout.SOUTH);
        JScrollPane detailsScroll = new JScrollPane(details);
        detailsScroll.setBorder(BorderFactory.createTitledBorder("Selected student (displayInfo)"));
        JSplitPane studentsTab = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tablePanel, detailsScroll);
        studentsTab.setResizeWeight(0.8);

        tabs.addTab("Students", studentsTab);
        tabs.addTab("Statistics & Charts", statistics);
        tabs.addTab("Activity Log", logPanel);
        return tabs;
    }

    /**
     * Builds the status bar (message, record count, progress indicator).
     *
     * @return the status bar
     */
    private JComponent buildStatusBar() {
        JPanel bar = new JPanel(new BorderLayout(8, 0));
        bar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, java.awt.Color.LIGHT_GRAY),
                BorderFactory.createEmptyBorder(3, 8, 3, 8)));
        progress.setIndeterminate(true);
        progress.setVisible(false);
        progress.setPreferredSize(new Dimension(140, 14));
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.add(countLabel);
        right.add(progress);
        bar.add(statusLabel, BorderLayout.CENTER);
        bar.add(right, BorderLayout.EAST);
        return bar;
    }

    /** Installs the keyboard shortcuts listed in Help → Keyboard Shortcuts. */
    private void installShortcuts() {
        JComponent root = getRootPane();
        bindKey(root, KeyStroke.getKeyStroke(KeyEvent.VK_N, KeyEvent.CTRL_DOWN_MASK), "add", addAction);
        bindKey(root, KeyStroke.getKeyStroke(KeyEvent.VK_U, KeyEvent.CTRL_DOWN_MASK), "update", updateAction);
        bindKey(root, KeyStroke.getKeyStroke(KeyEvent.VK_E, KeyEvent.CTRL_DOWN_MASK), "export", exportAction);
        bindKey(root, KeyStroke.getKeyStroke(KeyEvent.VK_I, KeyEvent.CTRL_DOWN_MASK), "import", importAction);
        bindKey(root, KeyStroke.getKeyStroke(KeyEvent.VK_F5, 0), "refresh", displayAllAction);
        bindKey(root, KeyStroke.getKeyStroke(KeyEvent.VK_F, KeyEvent.CTRL_DOWN_MASK), "search", new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                searchField.requestFocusInWindow();
                searchField.selectAll();
            }
        });
        table.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), "remove");
        table.getActionMap().put("remove", removeAction);
    }

    /**
     * Binds a window-wide keyboard shortcut.
     *
     * @param c      component whose input map is used
     * @param key    key stroke
     * @param name   action key
     * @param action action to run
     */
    private static void bindKey(JComponent c, KeyStroke key, String name, Action action) {
        c.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(key, name);
        c.getActionMap().put(name, action);
    }

    /** Shows {@link Student#displayInfo()} of the selected row in the details pane. */
    private void showSelectedDetails() {
        int row = table.getSelectedRow();
        if (row < 0) {
            details.setText("Select a student to see the details.");
            return;
        }
        Student s = tableModel.getStudentAt(table.convertRowIndexToModel(row));
        details.setText(s.displayInfo() + System.lineSeparator() + "Version    : " + s.getVersion());
        details.setCaretPosition(0);
    }

    /** Opens (or brings to front) the course catalogue dialog. */
    private void openCourseManager() {
        if (controller == null) {
            return;
        }
        if (courseDialog == null || !courseDialog.isDisplayable()) {
            courseDialog = new CourseManagerDialog(this, courses, controller::saveCourse, controller::removeCourse);
        }
        courseDialog.setVisible(true);
        courseDialog.toFront();
    }

    // ================================================================== StudentView

    @Override
    public void showStudents(Page<Student> page, boolean searchMode) {
        String selected = getSelectedStudentId().orElse(null);
        tableModel.setStudents(page.items());
        if (selected != null) {
            int idx = tableModel.indexOf(selected);
            if (idx >= 0) {
                table.setRowSelectionInterval(idx, idx);
            }
        }
        boolean paging = !searchMode;
        pageLabel.setText(searchMode ? "Search results" : "Page " + (page.pageIndex() + 1) + " of " + page.totalPages());
        firstPage.setEnabled(paging && page.hasPrevious());
        prevPage.setEnabled(paging && page.hasPrevious());
        nextPage.setEnabled(paging && page.hasNext());
        lastPage.setEnabled(paging && page.hasNext());
        pageSize.setEnabled(paging);
        countLabel.setText(searchMode ? page.totalItems() + " match(es)" : page.totalItems() + " student(s)");
        updateHeaderArrows();
        tabs.setTitleAt(0, "Students (" + page.totalItems() + ")");
    }

    /** Shows ▲/▼ next to the column the table is sorted by. */
    private void updateHeaderArrows() {
        if (controller == null) {
            return;
        }
        StudentSortField field = controller.getSortField();
        for (int i = 0; i < tableModel.getColumnCount(); i++) {
            String name = tableModel.getColumnName(i);
            boolean sorted = tableModel.sortFieldForColumn(i).filter(f -> f == field).isPresent()
                    && (field != StudentSortField.GRADE || i == StudentTableModel.GRADE_COLUMN);
            table.getColumnModel().getColumn(i).setHeaderValue(sorted ? name + (controller.isAscending() ? " ▲" : " ▼") : name);
        }
        table.getTableHeader().repaint();
    }

    @Override
    public void showChartData(List<Student> students) {
        statistics.setChartData(students);
    }

    @Override
    public void showAverage(double average, GradeStatistics stats, AverageFilter filter) {
        statistics.showAverage(average, stats, filter);
        tabs.setSelectedIndex(1);
        setStatus(String.format(java.util.Locale.ROOT, "Average grade (%s): %.2f", filter.describe(), average));
    }

    @Override
    public void showCourses(List<Course> list) {
        this.courses = List.copyOf(list);
        form.setCourses(list);
        statistics.setCourses(list);
        if (courseDialog != null && courseDialog.isDisplayable()) {
            courseDialog.setCourses(list);
        }
    }

    @Override
    public void showHistory(String studentId, List<HistoryEntry> history) {
        new HistoryDialog(this, studentId, history).setVisible(true);
    }

    @Override
    public void setBusy(boolean busy, String message) {
        busyCount = Math.max(0, busyCount + (busy ? 1 : -1));
        progress.setVisible(busyCount > 0);
        setCursor(busyCount > 0 ? Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR) : Cursor.getDefaultCursor());
        if (busy) {
            statusLabel.setText(message);
        }
    }

    @Override
    public void setStatus(String message) {
        statusLabel.setText(message);
    }

    @Override
    public void log(String message) {
        logPanel.append(message);
    }

    @Override
    public void showInfo(String title, String message) {
        JOptionPane.showMessageDialog(this, message, title, JOptionPane.INFORMATION_MESSAGE);
    }

    @Override
    public void showError(String title, String message) {
        JOptionPane.showMessageDialog(this, message, title, JOptionPane.ERROR_MESSAGE);
    }

    @Override
    public void highlightInvalidField(String field) {
        form.highlight(field);
    }

    @Override
    public boolean confirm(String title, String message) {
        int type = title.toLowerCase(java.util.Locale.ROOT).contains("remove") || title.toLowerCase(java.util.Locale.ROOT).contains("delete")
                ? JOptionPane.WARNING_MESSAGE : JOptionPane.QUESTION_MESSAGE;
        return JOptionPane.showConfirmDialog(this, message, title, JOptionPane.YES_NO_OPTION, type) == JOptionPane.YES_OPTION;
    }

    @Override
    public boolean askRetry(String title, String message) {
        Object[] options = {"Retry", "Cancel"};
        return JOptionPane.showOptionDialog(this, message, title, JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE,
                null, options, options[0]) == 0;
    }

    @Override
    public StudentFormData getFormData() {
        return form.getFormData();
    }

    @Override
    public void clearForm() {
        form.clear();
    }

    @Override
    public Optional<String> getSelectedStudentId() {
        int row = table.getSelectedRow();
        if (row < 0 || row >= tableModel.getRowCount()) {
            return Optional.empty();
        }
        return Optional.of(tableModel.getStudentAt(table.convertRowIndexToModel(row)).getStudentID());
    }

    @Override
    public Optional<String> chooseStudent(String title, Function<String, List<Student>> search) {
        return new StudentPickerDialog(this, title, search).showDialog();
    }

    @Override
    public Optional<Student> editStudent(Student student, List<Course> available) {
        return new StudentEditDialog(this, student, available).showDialog();
    }

    @Override
    public Optional<Path> chooseFile(boolean save, String title, String suggestedName, String extension) {
        JFileChooser chooser = new JFileChooser(new File(System.getProperty("user.dir")));
        chooser.setDialogTitle(title);
        chooser.setFileFilter(new FileNameExtensionFilter(extension.toUpperCase(java.util.Locale.ROOT) + " files", extension));
        if (suggestedName != null) {
            chooser.setSelectedFile(new File(suggestedName));
        }
        int result = save ? chooser.showSaveDialog(this) : chooser.showOpenDialog(this);
        if (result != JFileChooser.APPROVE_OPTION) {
            return Optional.empty();
        }
        File f = chooser.getSelectedFile();
        if (save && !f.getName().toLowerCase(java.util.Locale.ROOT).endsWith("." + extension)) {
            f = new File(f.getParentFile(), f.getName() + "." + extension);
        }
        if (save && f.exists() && !confirm("Overwrite file", f.getName() + " already exists. Overwrite it?")) {
            return Optional.empty();
        }
        return Optional.of(f.toPath());
    }

    @Override
    public Optional<ConflictStrategy> chooseConflictStrategy() {
        String[] labels = {
                "Skip students whose ID already exists (recommended)",
                "Overwrite existing students with the file's data",
                "Abort the whole import if any ID already exists"};
        Object choice = JOptionPane.showInputDialog(this, "What should happen when a student ID already exists?",
                "Import options", JOptionPane.QUESTION_MESSAGE, null, labels, labels[0]);
        if (choice == null) {
            return Optional.empty();
        }
        int idx = java.util.Arrays.asList(labels).indexOf(choice);
        return Optional.of(ConflictStrategy.values()[idx]);
    }
}
