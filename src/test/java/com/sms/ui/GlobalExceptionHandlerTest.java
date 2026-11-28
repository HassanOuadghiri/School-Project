package com.sms.ui;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GlobalExceptionHandlerTest {

    @Test
    void logsEveryErrorButRateLimitsNotifications() throws Exception {
        List<String> shown = new ArrayList<>();
        GlobalExceptionHandler handler = new GlobalExceptionHandler((thread, error) -> shown.add(thread + ":" + error.getMessage()));
        handler.uncaughtException(Thread.currentThread(), new IllegalStateException("first"));
        handler.uncaughtException(Thread.currentThread(), new IllegalStateException("second"));
        assertEquals(2, handler.getHandledCount());
        assertEquals(1, shown.size(), "second notification suppressed within the interval");

        GlobalExceptionHandler broken = new GlobalExceptionHandler((t, e) -> {
            throw new RuntimeException("notifier failed");
        });
        broken.uncaughtException(Thread.currentThread(), new RuntimeException("x")); // must not throw
        new GlobalExceptionHandler(null).uncaughtException(Thread.currentThread(), new RuntimeException("y"));

        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        try {
            GlobalExceptionHandler.install(handler);
            assertSame(handler, Thread.getDefaultUncaughtExceptionHandler());
            Thread t = new Thread(() -> {
                throw new IllegalArgumentException("in thread");
            });
            t.start();
            t.join();
            assertEquals(3, handler.getHandledCount());
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previous);
        }
    }
}
