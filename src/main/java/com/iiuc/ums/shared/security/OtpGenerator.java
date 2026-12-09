package com.iiuc.ums.shared.security;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;

/** Six-digit one-time codes from a cryptographically secure random source. */
@Component
public class OtpGenerator {

    private final SecureRandom random = new SecureRandom();

    public String sixDigits() {
        return String.format("%06d", random.nextInt(1_000_000));
    }
}
