package com.sms;

import com.sms.exception.StudentManagementException;
import com.sms.service.CachingStudentManager;
import com.sms.service.LoggingStudentManager;
import com.sms.service.SampleDataSeeder;
import com.sms.service.StudentManager;
import com.sms.service.StudentManagerImpl;
import com.sms.ui.GlobalExceptionHandler;
import com.sms.ui.component.UiLogHandler;
import com.sms.ui.controller.StudentController;
import com.sms.ui.controller.SwingTaskRunner;
import com.sms.ui.view.MainFrame;
import com.sms.util.LoggingConfig;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.GraphicsEnvironment;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Application entry point.
 *
 * <pre>
 * java -jar student-management-system-1.0.0-all.jar [--db path/to/file.db] [--no-seed]
 * </pre>
 *
 * Wiring (composition root): logging → global exception handler → singleton
 * {@link StudentManagerImpl} → decorators (caching, logging) → MVC (controller + main frame).
 */
public final class App {

    /** Logger of this class. */
    private static final Logger LOG = Logger.getLogger(App.class.getName());

    /** Not instantiable - use {@link #main(String[])}. */
    private App() {
    }

    /**
     * Starts the GUI.
     *
     * @param args {@code --db <file>} to choose the database file, {@code --no-seed} to skip demo data
     */
    public static void main(String[] args) {
        LoggingConfig.configure();
        boolean seed = true;
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--db") && i + 1 < args.length) {
                System.setProperty(StudentManagerImpl.DB_PATH_PROPERTY, args[++i]);
            } else if (args[i].startsWith("--db=")) {
                System.setProperty(StudentManagerImpl.DB_PATH_PROPERTY, args[i].substring(5));
            } else if (args[i].equals("--no-seed")) {
                seed = false;
            } else if (args[i].equals("--help")) {
                System.out.println("Usage: java -jar sms.jar [--db <file>] [--no-seed]");
                return;
            }
        }
        if (GraphicsEnvironment.isHeadless()) {
            System.err.println("A graphical display is required to run the Student Management System.");
            System.exit(2);
        }
        GlobalExceptionHandler.install(new GlobalExceptionHandler((thread, error) -> SwingUtilities.invokeLater(() ->
                JOptionPane.showMessageDialog(null,
                        "An unexpected error occurred (" + thread + "):\n" + error
                                + "\n\nThe error was logged. You can continue working.",
                        "Unexpected error", JOptionPane.ERROR_MESSAGE))));
        setLookAndFeel();

        StudentManagerImpl impl;
        try {
            impl = StudentManagerImpl.getInstance();
            if (seed) {
                SampleDataSeeder.seedIfEmpty(impl);
            }
        } catch (StudentManagementException e) {
            LOG.log(Level.SEVERE, "Cannot open the database", e);
            JOptionPane.showMessageDialog(null, "Cannot open the database:\n" + e.getMessage(),
                    "Database error", JOptionPane.ERROR_MESSAGE);
            System.exit(1);
            return;
        }
        LoggingStudentManager logging = new LoggingStudentManager(new CachingStudentManager(impl));
        StudentManager manager = logging;

        SwingUtilities.invokeLater(() -> {
            MainFrame frame = new MainFrame();
            UiLogHandler uiHandler = new UiLogHandler(frame.getLogPanel()::append, Level.INFO);
            Logger.getLogger("com.sms").addHandler(uiHandler);
            StudentController controller = new StudentController(manager, frame, new SwingTaskRunner(n -> { }));
            frame.bind(controller);
            frame.addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosed(WindowEvent e) {
                    LOG.info(() -> "Performance metrics:\n" + logging.metricsReport());
                    Logger.getLogger("com.sms").removeHandler(uiHandler);
                    System.exit(0); // the shutdown hook closes the database
                }
            });
            frame.setVisible(true);
            controller.start();
            frame.log("Database: " + impl.getDatabaseConfig().jdbcUrl() + " (schema v" + impl.getSchemaVersion() + ")");
        });
    }

    /** Selects the Nimbus look and feel (falls back to the system one). */
    private static void setLookAndFeel() {
        try {
            for (UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
                if ("Nimbus".equals(info.getName())) {
                    UIManager.setLookAndFeel(info.getClassName());
                    return;
                }
            }
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (ReflectiveOperationException | javax.swing.UnsupportedLookAndFeelException e) {
            LOG.log(Level.FINE, "Default look and feel kept", e);
        }
    }
}
