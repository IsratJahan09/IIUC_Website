package com.iiuc.ums.identity.service;

import java.util.Locale;

/**
 * Emails are stored trimmed and lower-cased, so uniqueness and login are case-insensitive.
 */
public final class EmailNormalizer {

    private EmailNormalizer() {
    }

    public static String normalize(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
