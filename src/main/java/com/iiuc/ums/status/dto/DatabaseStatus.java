package com.iiuc.ums.status.dto;

/**
 * Result of the database connectivity check.
 *
 * @param status         "UP" or "DOWN"
 * @param product        database name and version when UP, otherwise null
 * @param message        safe, human-readable explanation (never contains credentials or hosts)
 * @param responseTimeMs time taken by the check in milliseconds
 */
public record DatabaseStatus(String status, String product, String message, long responseTimeMs) {

    public static final String UP = "UP";
    public static final String DOWN = "DOWN";

    public boolean isUp() {
        return UP.equals(status);
    }
}
