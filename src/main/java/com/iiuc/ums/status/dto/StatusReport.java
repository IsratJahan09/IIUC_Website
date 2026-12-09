package com.iiuc.ums.status.dto;

import java.time.Instant;
import java.util.List;

/**
 * Snapshot of the application's health, shown on /status and returned by /api/status.
 *
 * @param status "UP" when everything works, "DEGRADED" when the app runs but the database is unreachable
 */
public record StatusReport(
        String status,
        String application,
        String version,
        String javaVersion,
        String springBootVersion,
        List<String> activeProfiles,
        String uptime,
        Instant startedAt,
        Instant checkedAt,
        DatabaseStatus database) {

    public static final String UP = "UP";
    public static final String DEGRADED = "DEGRADED";

    public boolean isUp() {
        return UP.equals(status);
    }
}
