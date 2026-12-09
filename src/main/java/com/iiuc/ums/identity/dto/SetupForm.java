package com.iiuc.ums.identity.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * First-administrator setup: the registration fields plus the one-time setup token.
 */
public class SetupForm extends StudentRegistrationForm {

    @NotBlank(message = "Setup token is required")
    private String setupToken;

    public String getSetupToken() {
        return setupToken;
    }

    public void setSetupToken(String setupToken) {
        this.setupToken = setupToken;
    }

    @Override
    public void clearPasswords() {
        super.clearPasswords();
        this.setupToken = null;
    }
}
