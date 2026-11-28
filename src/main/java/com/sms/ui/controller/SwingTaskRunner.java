package com.sms.ui.controller;

import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * {@link TaskRunner} based on {@link SwingWorker}: the task runs on a worker thread, the callbacks
 * run on the Event Dispatch Thread, so database work never freezes the window.
 * A listener is informed about the number of running tasks (used for the busy indicator).
 */
public class SwingTaskRunner implements TaskRunner {

    /** Number of tasks currently running. */
    private final AtomicInteger running = new AtomicInteger();
    /** Informed whenever the number of running tasks changes. */
    private final IntConsumer runningListener;

    /**
     * Creates the runner.
     *
     * @param runningListener called on the EDT with the number of running tasks whenever it changes
     */
    public SwingTaskRunner(IntConsumer runningListener) {
        this.runningListener = runningListener;
    }

    @Override
    public <T> void run(String description, Callable<T> task, Consumer<T> onSuccess, Consumer<Throwable> onError) {
        runningListener.accept(running.incrementAndGet());
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                Thread.currentThread().setName("sms-worker: " + description);
                return task.call();
            }

            @Override
            protected void done() {
                runningListener.accept(running.decrementAndGet());
                try {
                    onSuccess.accept(get());
                } catch (ExecutionException e) {
                    onError.accept(e.getCause() != null ? e.getCause() : e);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    onError.accept(e);
                }
            }
        }.execute();
    }

    @Override
    public void runOnUi(Runnable action) {
        if (SwingUtilities.isEventDispatchThread()) {
            action.run();
        } else {
            SwingUtilities.invokeLater(action);
        }
    }
}
