package com.stockpulse;

import com.stockpulse.support.EmbeddedPostgresSupport;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Base64;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Runs the application on a developer machine with its own PostgreSQL, started
 * from bundled binaries. Start it with {@code mvn spring-boot:test-run}.
 *
 * <p>It lives in the test sources so that the embedded database never ends up
 * in the production jar. Data is kept in {@code backend/.localdb} between runs;
 * delete that folder to start from an empty database.
 */
public final class LocalDevApplication {

    private static final int DEFAULT_DB_PORT = 54329;

    /** Exists only in the throw-away local database of this launcher. */
    private static final String DEV_ADMIN_EMAIL = "admin@stockpulse.local";
    private static final String DEV_ADMIN_PASSWORD = "LocalAdmin-2026";

    private LocalDevApplication() {
    }

    public static void main(String[] args) {
        Path dataDirectory = Path.of(System.getProperty("stockpulse.localdb.dir", ".localdb")).toAbsolutePath();
        int port = Integer.getInteger("stockpulse.localdb.port", DEFAULT_DB_PORT);
        String jdbcUrl = "jdbc:postgresql://localhost:" + port + "/postgres";

        // When the application is killed rather than stopped (an IDE's Terminate button),
        // the database server keeps running. Use it instead of failing on the busy port.
        if (isAcceptingConnections(jdbcUrl)) {
            System.out.printf("Using the local PostgreSQL already running on port %d%n", port);
        } else {
            EmbeddedPostgres postgres = EmbeddedPostgresSupport.startPersistent(dataDirectory, port);
            jdbcUrl = EmbeddedPostgresSupport.jdbcUrl(postgres);
            System.out.printf("Started local PostgreSQL on port %d, data in %s%n", port, dataDirectory);
        }

        System.setProperty("spring.datasource.url", jdbcUrl);
        System.setProperty("spring.datasource.username", EmbeddedPostgresSupport.USERNAME);
        System.setProperty("spring.datasource.password", "");
        // Load the sample stocks and prices on start-up, so the screens have data to show.
        if (System.getProperty("stockpulse.market-data.sync.on-startup") == null
                && System.getenv("MARKET_DATA_SYNC_ON_STARTUP") == null) {
            System.setProperty("stockpulse.market-data.sync.on-startup", "true");
        }
        configureDevSecurity();

        StockPulseApplication.main(args);
    }

    /**
     * Development-only defaults, so the application starts without any environment set up.
     * A real deployment must supply JWT_SECRET, and ADMIN_EMAIL / ADMIN_PASSWORD if wanted.
     */
    private static void configureDevSecurity() {
        if (isUnset("JWT_SECRET", "stockpulse.security.jwt.secret")) {
            // A new key on every start: access tokens issued before a restart stop working and
            // clients transparently obtain new ones with their refresh token.
            byte[] key = new byte[32];
            new SecureRandom().nextBytes(key);
            System.setProperty("stockpulse.security.jwt.secret", Base64.getEncoder().encodeToString(key));
        }
        // Local development runs over plain HTTP, where some browsers drop a cookie marked Secure.
        if (System.getProperty("stockpulse.security.web.refresh-cookie-secure") == null) {
            System.setProperty("stockpulse.security.web.refresh-cookie-secure", "false");
        }
        if (isUnset("ADMIN_EMAIL", "stockpulse.security.bootstrap-admin.email")) {
            System.setProperty("stockpulse.security.bootstrap-admin.email", DEV_ADMIN_EMAIL);
            System.setProperty("stockpulse.security.bootstrap-admin.password", DEV_ADMIN_PASSWORD);
            System.out.printf("Local administrator: %s / %s%n", DEV_ADMIN_EMAIL, DEV_ADMIN_PASSWORD);
        }
    }

    private static boolean isUnset(String environmentVariable, String systemProperty) {
        String fromEnvironment = System.getenv(environmentVariable);
        return (fromEnvironment == null || fromEnvironment.isBlank()) && System.getProperty(systemProperty) == null;
    }

    private static boolean isAcceptingConnections(String jdbcUrl) {
        try (Connection ignored = DriverManager.getConnection(jdbcUrl, EmbeddedPostgresSupport.USERNAME, "")) {
            return true;
        } catch (SQLException e) {
            return false;
        }
    }
}
