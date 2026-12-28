package com.stockpulse.support;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Duration;

/**
 * Starts a real PostgreSQL server from bundled binaries, so neither Docker nor
 * a PostgreSQL installation is needed for integration tests and local runs.
 */
public final class EmbeddedPostgresSupport {

    public static final String USERNAME = "postgres";
    private static final String DATABASE = "postgres";

    /** The first start unpacks the binaries and initialises a cluster, which is slow on some machines. */
    private static final Duration STARTUP_TIMEOUT = Duration.ofSeconds(120);

    private EmbeddedPostgresSupport() {
    }

    /** A throw-away server on a free port; its data is deleted when the JVM exits. */
    public static EmbeddedPostgres startTemporary() {
        return start(EmbeddedPostgres.builder());
    }

    /** A server whose data survives restarts, for running the application locally. */
    public static EmbeddedPostgres startPersistent(Path dataDirectory, int port) {
        return start(EmbeddedPostgres.builder()
                .setDataDirectory(dataDirectory)
                .setCleanDataDirectory(false)
                .setPort(port));
    }

    public static String jdbcUrl(EmbeddedPostgres postgres) {
        return postgres.getJdbcUrl(USERNAME, DATABASE);
    }

    private static EmbeddedPostgres start(EmbeddedPostgres.Builder builder) {
        try {
            return builder.setPGStartupWait(STARTUP_TIMEOUT).start();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not start embedded PostgreSQL", e);
        }
    }
}
