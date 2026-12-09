package com.iiuc.ums.status.service;

import com.iiuc.ums.status.dto.DatabaseStatus;
import com.iiuc.ums.status.dto.StatusReport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.SpringBootVersion;
import org.springframework.boot.info.BuildProperties;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.lang.management.ManagementFactory;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

/**
 * Builds the health report for /status and /api/status.
 * The database check opens one pooled connection and validates it; it never runs business queries.
 */
@Service
public class StatusService {

    private static final Logger log = LoggerFactory.getLogger(StatusService.class);

    static final int DB_VALIDATION_TIMEOUT_SECONDS = 3;
    static final String DB_DOWN_MESSAGE =
            "Cannot connect to the database. Check that MySQL is running and that DB_URL, "
                    + "DB_USERNAME and DB_PASSWORD are correct.";
    static final String DEV_VERSION = "development build";

    private final DataSource dataSource;
    private final Environment environment;
    private final ObjectProvider<BuildProperties> buildProperties;

    public StatusService(DataSource dataSource, Environment environment,
                         ObjectProvider<BuildProperties> buildProperties) {
        this.dataSource = dataSource;
        this.environment = environment;
        this.buildProperties = buildProperties;
    }

    public StatusReport currentStatus() {
        DatabaseStatus database = checkDatabase();
        long startMillis = ManagementFactory.getRuntimeMXBean().getStartTime();
        long uptimeMillis = ManagementFactory.getRuntimeMXBean().getUptime();
        List<String> profiles = Arrays.asList(environment.getActiveProfiles());

        return new StatusReport(
                database.isUp() ? StatusReport.UP : StatusReport.DEGRADED,
                environment.getProperty("spring.application.name", "iiuc-ums"),
                applicationVersion(),
                Runtime.version().toString(),
                String.valueOf(SpringBootVersion.getVersion()),
                profiles.isEmpty() ? List.of("default") : List.copyOf(profiles),
                formatDuration(Duration.ofMillis(uptimeMillis)),
                Instant.ofEpochMilli(startMillis),
                Instant.now(),
                database);
    }

    /** Opens one connection from the pool and checks that it is valid. */
    public DatabaseStatus checkDatabase() {
        long started = System.nanoTime();
        try (Connection connection = dataSource.getConnection()) {
            boolean valid = connection.isValid(DB_VALIDATION_TIMEOUT_SECONDS);
            long elapsed = elapsedMillis(started);
            if (!valid) {
                return new DatabaseStatus(DatabaseStatus.DOWN, null, "The database connection is not valid.", elapsed);
            }
            DatabaseMetaData meta = connection.getMetaData();
            String product = meta.getDatabaseProductName() + " " + meta.getDatabaseProductVersion();
            return new DatabaseStatus(DatabaseStatus.UP, product, "Connected", elapsed);
        } catch (Exception ex) {
            // Details go to the server log only; the public page gets a safe message.
            log.warn("Database check failed: {}", ex.getMessage());
            return new DatabaseStatus(DatabaseStatus.DOWN, null, DB_DOWN_MESSAGE, elapsedMillis(started));
        }
    }

    private String applicationVersion() {
        BuildProperties build = buildProperties.getIfAvailable();
        return build != null ? build.getVersion() : DEV_VERSION;
    }

    private static long elapsedMillis(long startedNanos) {
        return (System.nanoTime() - startedNanos) / 1_000_000;
    }

    /** Formats a duration as e.g. "2d 3h 4m", "3h 4m 5s" or "45s". */
    public static String formatDuration(Duration duration) {
        long seconds = Math.max(0, duration.getSeconds());
        long days = seconds / 86_400;
        long hours = (seconds % 86_400) / 3_600;
        long minutes = (seconds % 3_600) / 60;
        long secs = seconds % 60;
        if (days > 0) {
            return days + "d " + hours + "h " + minutes + "m";
        }
        if (hours > 0) {
            return hours + "h " + minutes + "m " + secs + "s";
        }
        if (minutes > 0) {
            return minutes + "m " + secs + "s";
        }
        return secs + "s";
    }
}
