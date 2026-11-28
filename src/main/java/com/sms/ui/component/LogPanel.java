package com.sms.ui.component;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultCaret;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Scrolling, timestamped activity log ("Logs" tab). Thread-safe: {@link #append(String)} may be
 * called from any thread. Keeps at most {@value #MAX_LINES} lines.
 */
public final class LogPanel extends JPanel {

    /** Serialization version identifier. */
    private static final long serialVersionUID = 1L;

    /** Oldest lines are dropped beyond this count. */
    public static final int MAX_LINES = 2000;
    /** Timestamp format of log lines. */
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** Read-only text area holding the log. */
    private final JTextArea area = new JTextArea();

    /**
     * Creates the panel with a "Clear" button.
     */
    public LogPanel() {
        super(new BorderLayout());
        area.setEditable(false);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        area.setLineWrap(false);
        ((DefaultCaret) area.getCaret()).setUpdatePolicy(DefaultCaret.ALWAYS_UPDATE); // auto-scroll
        add(new JScrollPane(area), BorderLayout.CENTER);
        JButton clear = new JButton("Clear log");
        clear.addActionListener(e -> clear());
        JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        south.add(clear);
        add(south, BorderLayout.SOUTH);
        setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
    }

    /**
     * Appends a timestamped line.
     *
     * @param message the text
     */
    public void append(String message) {
        String line = "[" + LocalDateTime.now().format(TIME) + "] " + message + "\n";
        if (SwingUtilities.isEventDispatchThread()) {
            appendOnEdt(line);
        } else {
            SwingUtilities.invokeLater(() -> appendOnEdt(line));
        }
    }

    /**
     * Appends on the EDT and trims the oldest lines.
     *
     * @param line complete line including the timestamp
     */
    private void appendOnEdt(String line) {
        area.append(line);
        int excess = area.getLineCount() - MAX_LINES;
        if (excess > 0) {
            try {
                area.getDocument().remove(0, area.getLineEndOffset(excess - 1));
            } catch (BadLocationException ignored) {
                // cannot happen: offsets come from the document itself
            }
        }
    }

    /**
     * Removes all lines.
     */
    public void clear() {
        area.setText("");
    }

    /**
     * Returns the full log text.
     *
     * @return the text
     */
    public String getText() {
        return area.getText();
    }
}
