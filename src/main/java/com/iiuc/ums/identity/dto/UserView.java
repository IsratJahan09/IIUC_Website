package com.iiuc.ums.identity.dto;

import com.iiuc.ums.identity.entity.AccountStatus;
import com.iiuc.ums.identity.entity.Role;
import com.iiuc.ums.identity.entity.User;

import java.time.LocalDateTime;

/**
 * Read-only view of a user for pages. Never contains the password hash.
 */
public record UserView(
        Long id,
        String fullName,
        String email,
        String phone,
        Role role,
        AccountStatus status,
        String studentId,
        String employeeId,
        String designation,
        String statusReason,
        LocalDateTime statusChangedAt,
        LocalDateTime lastLoginAt,
        LocalDateTime createdAt) {

    public static UserView from(User u) {
        return new UserView(u.getId(), u.getFullName(), u.getEmail(), u.getPhone(), u.getRole(), u.getStatus(),
                u.getStudentId(), u.getEmployeeId(), u.getDesignation(), u.getStatusReason(),
                u.getStatusChangedAt(), u.getLastLoginAt(), u.getCreatedAt());
    }

    /** Up to two initials for the avatar badge. */
    public String initials() {
        if (fullName == null || fullName.isBlank()) {
            return "?";
        }
        String[] parts = fullName.trim().split("\\s+");
        String first = parts[0].substring(0, 1);
        String last = parts.length > 1 ? parts[parts.length - 1].substring(0, 1) : "";
        return (first + last).toUpperCase();
    }

    public boolean isPending() {
        return status == AccountStatus.PENDING_APPROVAL;
    }

    public boolean isActive() {
        return status == AccountStatus.ACTIVE;
    }

    public boolean isDeactivated() {
        return status == AccountStatus.DEACTIVATED;
    }

    public boolean isRejected() {
        return status == AccountStatus.REJECTED;
    }
}
