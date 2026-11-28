package com.sms.service;

import com.sms.exception.DataAccessException;

import java.time.Duration;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Retries an operation that failed with a <em>transient</em> {@link DataAccessException}
 * ({@link DataAccessException#isRetryable()}: database busy/locked, connection hiccup) using
 * exponential back-off. Other exceptions are propagated immediately.
 */
public final class RetryPolicy {

    /** Logger of this class. */
    private static final Logger LOG = Logger.getLogger(RetryPolicy.class.getName());

    /** Default policy: 3 attempts, 100 ms initial back-off. */
    public static final RetryPolicy DEFAULT = new RetryPolicy(3, Duration.ofMillis(100));
    /** Policy that never retries. */
    public static final RetryPolicy NONE = new RetryPolicy(1, Duration.ZERO);

    /** Total number of attempts. */
    private final int maxAttempts;
    /** Wait before the second attempt (doubled each retry). */
    private final Duration initialBackoff;

    /**
     * Creates a policy.
     *
     * @param maxAttempts    total attempts (≥ 1)
     * @param initialBackoff wait before the second attempt; doubled each time
     */
    public RetryPolicy(int maxAttempts, Duration initialBackoff) {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts must be >= 1");
        }
        this.maxAttempts = maxAttempts;
        this.initialBackoff = initialBackoff;
    }

    /**
     * Executes the action, retrying transient failures.
     *
     * @param operation name used in log messages
     * @param action    the action
     * @param <T>       result type
     * @return the action's result
     * @throws DataAccessException the last failure once all attempts are used
     */
    public <T> T execute(String operation, Supplier<T> action) {
        long wait = initialBackoff.toMillis();
        for (int attempt = 1; ; attempt++) {
            try {
                return action.get();
            } catch (DataAccessException e) {
                if (!e.isRetryable() || attempt >= maxAttempts) {
                    throw e;
                }
                final int a = attempt;
                LOG.warning(() -> operation + " failed (attempt " + a + "/" + maxAttempts + "), retrying: " + e.getMessage());
                sleep(wait);
                wait *= 2;
            }
        }
    }

    /**
     * Executes an action without result.
     *
     * @param operation name used in log messages
     * @param action    the action
     */
    public void run(String operation, Runnable action) {
        execute(operation, () -> {
            action.run();
            return null;
        });
    }

    /**
     * Returns the maximum number of attempts.
     *
     * @return attempts
     */
    public int getMaxAttempts() {
        return maxAttempts;
    }

    /**
     * Sleeps, restoring the interrupt flag if interrupted.
     *
     * @param millis time to sleep
     */
    private static void sleep(long millis) {
        if (millis <= 0) {
            return;
        }
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
