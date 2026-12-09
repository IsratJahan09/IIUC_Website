package com.iiuc.ums.identity.entity;

/**
 * Lifecycle of an account. Only ACTIVE accounts can sign in.
 */
public enum AccountStatus {
    PENDING_APPROVAL("Pending approval"),
    ACTIVE("Active"),
    DEACTIVATED("Deactivated"),
    REJECTED("Rejected");

    private final String displayName;

    AccountStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
