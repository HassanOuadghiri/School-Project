package com.sms.domain;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/**
 * Generates unique, non-guessable, alphanumeric student IDs such as {@code S7K2Q9XW4MZ1}.
 *
 * <p>Algorithm: a random {@link UUID}, the current nano time and a process-wide counter are hashed
 * with SHA-256; the hash is encoded in base 36 and the first {@value #RANDOM_LENGTH} characters are
 * prefixed with {@code "S"}. With 36<sup>11</sup> ≈ 1.3·10<sup>17</sup> possibilities collisions are
 * practically impossible; the database primary key is the final safety net and the service
 * regenerates an ID on the (theoretical) collision.</p>
 *
 * <p>The class implements {@link Supplier} so that another strategy can be plugged into
 * {@link StudentFactory} (for instance a deterministic generator in tests).</p>
 */
public final class StudentIdGenerator implements Supplier<String> {

    /** Shared default instance (the class is stateless apart from a thread-safe counter). */
    public static final StudentIdGenerator INSTANCE = new StudentIdGenerator();

    /** Prefix that marks generated IDs. */
    public static final String PREFIX = "S";
    /** Number of hash characters after the prefix. */
    public static final int RANDOM_LENGTH = 11;

    /** Mixed into the hash so two IDs generated in the same nanosecond still differ. */
    private static final AtomicLong COUNTER = new AtomicLong();

    /** Use {@link #INSTANCE} or {@link #generate()}. */
    private StudentIdGenerator() {
    }

    /**
     * Generates a new ID.
     *
     * @return a 12 character upper-case alphanumeric ID
     */
    public static String generate() {
        String seed = UUID.randomUUID() + ":" + System.nanoTime() + ":" + COUNTER.incrementAndGet();
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(seed.getBytes(StandardCharsets.UTF_8));
            String base36 = new BigInteger(1, hash).toString(36).toUpperCase(Locale.ROOT);
            return PREFIX + base36.substring(0, RANDOM_LENGTH);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 is mandatory on every Java platform; fall back to the UUID itself just in case.
            return PREFIX + UUID.randomUUID().toString().replace("-", "")
                    .substring(0, RANDOM_LENGTH).toUpperCase(Locale.ROOT);
        }
    }

    /**
     * {@inheritDoc}
     *
     * @return a newly generated ID
     */
    @Override
    public String get() {
        return generate();
    }
}
