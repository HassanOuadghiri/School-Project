package com.sms.util;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.LogManager;
import java.util.logging.Logger;

/**
 * Loads {@code logging.properties} from the classpath and makes sure the {@code logs/} directory
 * exists (the file handler cannot create it). A user supplied
 * {@code -Djava.util.logging.config.file=...} takes precedence.
 */
public final class LoggingConfig {

    /** Whether {@link #configure()} already ran. */
    private static volatile boolean configured;

    /** Utility class - not instantiable. */
    private LoggingConfig() {
    }

    /**
     * Configures java.util.logging once; later calls are no-ops.
     */
    public static synchronized void configure() {
        if (configured) {
            return;
        }
        configured = true;
        if (System.getProperty("java.util.logging.config.file") != null) {
            return;
        }
        try {
            Files.createDirectories(Path.of("logs"));
        } catch (IOException e) {
            System.err.println("Cannot create logs directory: " + e.getMessage());
        }
        try (InputStream in = LoggingConfig.class.getClassLoader().getResourceAsStream("logging.properties")) {
            if (in != null) {
                LogManager.getLogManager().readConfiguration(in);
            }
        } catch (IOException | RuntimeException e) {
            Logger.getAnonymousLogger().warning("Logging configuration failed, using defaults: " + e.getMessage());
        }
    }
}
