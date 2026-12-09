package com.iiuc.ums.shared.validation;

/**
 * Shared regular expressions for form validation.
 */
public final class ValidationPatterns {

    /** 8-64 chars, at least one lower-case letter, one upper-case letter and one digit. */
    public static final String STRONG_PASSWORD = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).{8,64}$";

    public static final String STRONG_PASSWORD_MESSAGE =
            "Password must be 8-64 characters and include an upper-case letter, a lower-case letter and a digit";

    /** Optional Bangladeshi mobile number: 01XXXXXXXXX or +8801XXXXXXXXX. Empty is allowed. */
    public static final String OPTIONAL_BD_PHONE = "^$|^(\\+?880|0)1[3-9]\\d{8}$";

    private ValidationPatterns() {
    }
}
