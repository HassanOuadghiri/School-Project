package com.sms.ui.component;

import java.util.function.Consumer;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.SimpleFormatter;

/**
 * java.util.logging {@link Handler} that forwards records to the GUI's log panel, so warnings and
 * errors from every layer appear in the "Activity Log" tab.
 */
public final class UiLogHandler extends Handler {

    /** Receives the formatted messages. */
    private final Consumer<String> sink;

    /**
     * Creates the handler.
     *
     * @param sink receives formatted messages (e.g. {@link LogPanel#append(String)})
     * @param level minimum level to forward
     */
    public UiLogHandler(Consumer<String> sink, Level level) {
        this.sink = sink;
        setLevel(level);
        setFormatter(new SimpleFormatter());
    }

    @Override
    public void publish(LogRecord record) {
        if (record == null || !isLoggable(record)) {
            return;
        }
        String logger = record.getLoggerName() == null ? "" : record.getLoggerName();
        String shortName = logger.substring(logger.lastIndexOf('.') + 1);
        String text = getFormatter().formatMessage(record);
        if (record.getThrown() != null) {
            text += " (" + record.getThrown() + ")";
        }
        sink.accept(record.getLevel().getName() + " " + shortName + ": " + text);
    }

    @Override
    public void flush() {
        // nothing buffered
    }

    @Override
    public void close() {
        // nothing to release
    }
}
