package com.iiuc.ums.identity.entity;

/**
 * System roles. Each user has exactly one role.
 */
public enum Role {
    ADMIN("Administrator", "/admin/dashboard"),
    STUDENT("Student", "/student/dashboard"),
    INSTRUCTOR("Instructor", "/instructor/dashboard"),
    STAFF("Staff", "/staff/dashboard");

    private final String displayName;
    private final String dashboardPath;

    Role(String displayName, String dashboardPath) {
        this.displayName = displayName;
        this.dashboardPath = dashboardPath;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDashboardPath() {
        return dashboardPath;
    }

    /** Spring Security authority, e.g. {@code ROLE_ADMIN}. */
    public String authority() {
        return "ROLE_" + name();
    }
}
