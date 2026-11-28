package com.sms.ui.controller;

import java.util.concurrent.Callable;
import java.util.function.Consumer;

/** Synchronous {@link TaskRunner} for tests. */
class DirectTaskRunner implements TaskRunner {

    int tasks;

    @Override
    public <T> void run(String description, Callable<T> task, Consumer<T> onSuccess, Consumer<Throwable> onError) {
        tasks++;
        T result;
        try {
            result = task.call();
        } catch (Exception e) {
            onError.accept(e);
            return;
        }
        onSuccess.accept(result);
    }

    @Override
    public void runOnUi(Runnable action) {
        action.run();
    }
}
