package com.sms.ui.controller;

import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class SwingTaskRunnerTest {

    @Test
    void runsInBackgroundAndCallsBackOnEdt() throws Exception {
        List<Integer> running = new CopyOnWriteArrayList<>();
        SwingTaskRunner runner = new SwingTaskRunner(running::add);
        CountDownLatch done = new CountDownLatch(2);
        AtomicBoolean workerWasEdt = new AtomicBoolean(true);
        AtomicBoolean callbackOnEdt = new AtomicBoolean();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        runner.run("ok", () -> {
            workerWasEdt.set(SwingUtilities.isEventDispatchThread());
            return 42;
        }, r -> {
            callbackOnEdt.set(SwingUtilities.isEventDispatchThread() && r == 42);
            done.countDown();
        }, e -> fail(e));
        runner.run("fails", () -> {
            throw new IllegalStateException("boom");
        }, r -> fail("unexpected"), e -> {
            failure.set(e);
            done.countDown();
        });
        assertTrue(done.await(10, TimeUnit.SECONDS));
        assertFalse(workerWasEdt.get());
        assertTrue(callbackOnEdt.get());
        assertEquals("boom", failure.get().getMessage());
        SwingUtilities.invokeAndWait(() -> { });
        assertEquals(0, running.get(running.size() - 1));

        AtomicBoolean ran = new AtomicBoolean();
        runner.runOnUi(() -> ran.set(SwingUtilities.isEventDispatchThread()));
        SwingUtilities.invokeAndWait(() -> runner.runOnUi(() -> { }));
        SwingUtilities.invokeAndWait(() -> { });
        assertTrue(ran.get());
    }
}
