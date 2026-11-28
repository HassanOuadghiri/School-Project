package com.sms.ui.controller;

import java.util.concurrent.Callable;
import java.util.function.Consumer;

/**
 * Abstraction over "run this off the UI thread, then report back on the UI thread".
 * The production implementation is {@link SwingTaskRunner} (SwingWorker); tests use a synchronous
 * implementation so the controller can be tested without threads or a display.
 */
public interface TaskRunner {

    /**
     * Runs a task in the background.
     *
     * @param description short text shown while the task runs (status bar)
     * @param task        the work; runs on a background thread
     * @param onSuccess   receives the result on the UI thread
     * @param onError     receives the failure on the UI thread
     * @param <T>         result type
     */
    <T> void run(String description, Callable<T> task, Consumer<T> onSuccess, Consumer<Throwable> onError);

    /**
     * Runs an action on the UI thread (immediately if already on it).
     *
     * @param action the action
     */
    void runOnUi(Runnable action);
}
