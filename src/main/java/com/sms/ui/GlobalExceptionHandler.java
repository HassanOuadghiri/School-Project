package com.sms.ui;

import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Last line of defence: installed with {@link Thread#setDefaultUncaughtExceptionHandler}, it logs
 * every exception nobody caught (including those on the Event Dispatch Thread) and informs the
 * user instead of letting the application fail silently. Notifications are rate-limited so an
 * error repeated in a paint loop cannot flood the screen with dialogs.
 */
public class GlobalExceptionHandler implements Thread.UncaughtExceptionHandler {

    /** Logger of this class. */
    private static final Logger LOG = Logger.getLogger(GlobalExceptionHandler.class.getName());

    /** Minimum time between two user notifications. */
    public static final long NOTIFY_INTERVAL_MS = 2000;

    /** Shows an error to the user; may be {@code null}. */
    private final BiConsumer<String, Throwable> notifier;
    /** Time (ms) of the last user notification, for rate limiting. */
    private final AtomicLong lastNotification = new AtomicLong();
    /** Number of exceptions handled. */
    private final AtomicLong handled = new AtomicLong();

    /**
     * Creates the handler.
     *
     * @param notifier shows the error to the user (thread name, exception); may be {@code null}
     */
    public GlobalExceptionHandler(BiConsumer<String, Throwable> notifier) {
        this.notifier = notifier;
    }

    /**
     * Installs a handler as the JVM-wide default.
     *
     * @param handler the handler
     */
    public static void install(GlobalExceptionHandler handler) {
        Thread.setDefaultUncaughtExceptionHandler(handler);
    }

    @Override
    public void uncaughtException(Thread thread, Throwable error) {
        handled.incrementAndGet();
        LOG.log(Level.SEVERE, "Uncaught exception in thread '" + thread.getName() + "'", error);
        long now = System.currentTimeMillis();
        long last = lastNotification.get();
        if (notifier != null && now - last >= NOTIFY_INTERVAL_MS && lastNotification.compareAndSet(last, now)) {
            try {
                notifier.accept(thread.getName(), error);
            } catch (RuntimeException e) {
                LOG.log(Level.SEVERE, "Error notifier failed", e);
            }
        }
    }

    /**
     * Number of exceptions handled so far.
     *
     * @return count
     */
    public long getHandledCount() {
        return handled.get();
    }
}
