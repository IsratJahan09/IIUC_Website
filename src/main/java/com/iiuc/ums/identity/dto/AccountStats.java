package com.iiuc.ums.identity.dto;

/**
 * Account counts for the administrator dashboard (active accounts per role + pending approvals).
 */
public record AccountStats(
        long activeStudents,
        long activeInstructors,
        long activeStaff,
        long activeAdmins,
        long pendingApprovals,
        long deactivated) {
}
